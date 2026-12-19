"""Trains the two on-device models and measures them on held-out data.

  url.tflite  phishing URL vs normal URL      msg.tflite  scam / spam message vs normal message
Run through Docker (see ml/README.md). Writes ml/out/*.tflite, metrics.json and golden.json.
"""
import csv, io, json, os, random, time, zipfile
import numpy as np
import tensorflow as tf
from sklearn.model_selection import GroupShuffleSplit
from sklearn.metrics import accuracy_score, precision_score, recall_score, f1_score, confusion_matrix
import features as F
import indian_samples

SEED = 42
random.seed(SEED); np.random.seed(SEED); tf.keras.utils.set_random_seed(SEED)
OUT = "out"; os.makedirs(OUT, exist_ok=True)
rng = random.Random(SEED)

# ---------------------------------------------------------------- URLs
PATHS = ["", "/", "/login", "/signin", "/account", "/account/settings", "/index.html", "/about", "/contact", "/products/{n}",
         "/search?q={w}", "/news/2024/{n}", "/blog/{w}-{w}", "/help/{w}", "/user/{n}/profile", "/en/{w}", "/category/{w}/{n}", "/watch?v={w}{n}", "/wiki/{w}"]
WORDS = ["home", "offer", "price", "travel", "music", "cricket", "recipe", "phone", "school", "weather", "movie", "jobs", "health", "bank", "pay"]

def fake_path():
    p = rng.choice(PATHS)
    return p.replace("{n}", str(rng.randint(1, 99999))).replace("{w}", rng.choice(WORDS))

def load_urls(n_each=40000):
    from urllib.parse import urlparse
    phish = []
    with open("data/phishing-links-ACTIVE.txt", encoding="utf-8", errors="ignore") as f:
        for line in f:
            line = line.strip()
            if line.startswith("http") and 8 < len(line) < 300:
                phish.append(line)
    rng.shuffle(phish); phish = phish[:n_each]
    with zipfile.ZipFile("data/tranco.zip") as z:
        rows = io.TextIOWrapper(z.open(z.namelist()[0]), encoding="utf-8").read().splitlines()
    domains = [r.split(",")[1] for r in rows[:100000]]
    rng.shuffle(domains)
    legit = []
    for d in domains[:n_each]:
        host = d if rng.random() < 0.5 else "www." + d
        legit.append(("https://" if rng.random() < 0.9 else "http://") + host + fake_path())
    return phish, legit, [urlparse(u).hostname or u for u in phish], [urlparse(u).hostname or u for u in legit]

# ---------------------------------------------------------------- messages
def load_sms():
    with zipfile.ZipFile("data/sms.zip") as z:
        text = z.read("SMSSpamCollection").decode("utf-8", errors="ignore")
    spam, ham = [], []
    for line in text.splitlines():
        label, _, msg = line.partition("\t")
        (spam if label == "spam" else ham).append(msg)
    return spam, ham

# ---------------------------------------------------------------- model
class MaskedMean(tf.keras.layers.Layer):
    """Mean of the embeddings of the real (non-zero) ids, ignoring padding."""
    def call(self, inputs):
        emb, ids = inputs
        mask = tf.cast(tf.not_equal(ids, 0), tf.float32)[..., None]
        return tf.reduce_sum(emb * mask, axis=1) / tf.maximum(tf.reduce_sum(mask, axis=1), 1.0)

def build(buckets, length):
    ids = tf.keras.Input(shape=(length,), dtype="int32")
    emb = tf.keras.layers.Embedding(buckets + 1, 16)(ids)
    pooled = MaskedMean()([emb, ids])
    h = tf.keras.layers.Dense(16, activation="relu")(pooled)
    out = tf.keras.layers.Dense(1, activation="sigmoid")(h)
    return tf.keras.Model(ids, out)

def group_split(y, groups, seed):
    """80/10/10 by group, so one host (URLs) or one template (messages) is never on both sides of a split."""
    idx = np.arange(len(y))
    tr, rest = next(GroupShuffleSplit(1, test_size=0.2, random_state=seed).split(idx, y, groups))
    va_i, te_i = next(GroupShuffleSplit(1, test_size=0.5, random_state=seed).split(rest, y[rest], np.array(groups)[rest]))
    return tr, rest[va_i], rest[te_i]

def train_and_eval(name, texts, y, groups, sources, tokenize, buckets, length, target_precision=0.99):
    X = np.array([tokenize(t) for t in texts], dtype=np.int32)
    y = np.array(y, dtype=np.float32)
    tr, va, te = group_split(y, groups, SEED)
    model = build(buckets, length)
    model.compile(optimizer=tf.keras.optimizers.Adam(0.003), loss="binary_crossentropy")
    model.fit(X[tr], y[tr], validation_data=(X[va], y[va]), epochs=10, batch_size=128, verbose=2)
    pv = model.predict(X[va], verbose=0).ravel()
    # Pick the lowest threshold that keeps validation precision at the target (few false alarms), never below 0.5.
    thr = 0.5
    for t in np.arange(0.5, 0.99, 0.01):
        pred = pv >= t
        if pred.sum() and precision_score(y[va], pred) >= target_precision:
            thr = float(t); break
    pt = model.predict(X[te], verbose=0).ravel()
    pred = pt >= thr
    tn, fp, fn, tp = confusion_matrix(y[te], pred).ravel()
    by_source = {src: float(accuracy_score(y[te][np.array(sources)[te] == src], pred[np.array(sources)[te] == src])) for src in sorted(set(sources)) if (np.array(sources)[te] == src).any()}
    m = dict(accuracy_by_source=by_source, accuracy=float(accuracy_score(y[te], pred)), precision=float(precision_score(y[te], pred)),
             recall=float(recall_score(y[te], pred)), f1=float(f1_score(y[te], pred)),
             false_positive_rate=float(fp / (fp + tn)), threshold=thr, test_size=int(len(te)),
             train_size=int(len(tr)), positives=int(y.sum()), negatives=int(len(y) - y.sum()))
    conv = tf.lite.TFLiteConverter.from_keras_model(model)
    tfl = conv.convert()
    path = f"{OUT}/{name}.tflite"
    open(path, "wb").write(tfl)
    m["model_kb"] = round(len(tfl) / 1024, 1)
    # Latency of the exported model on this (desktop) CPU; the app measures its own on the phone.
    it = tf.lite.Interpreter(model_content=tfl); it.allocate_tensors()
    inp, outp = it.get_input_details()[0], it.get_output_details()[0]
    sample = X[te][:1]; times = []
    for _ in range(200):
        t0 = time.perf_counter(); it.set_tensor(inp["index"], sample); it.invoke(); it.get_tensor(outp["index"]); times.append((time.perf_counter() - t0) * 1000)
    m["desktop_ms_median"] = round(float(np.median(times)), 3)
    # Golden vectors: the app's tokenizer and model must reproduce these.
    gold = []
    for i in te[:12]:
        it.set_tensor(inp["index"], X[i:i + 1]); it.invoke()
        gold.append(dict(text=texts[i], ids=X[i].tolist(), prob=float(it.get_tensor(outp["index"])[0][0])))
    return m, gold

if __name__ == "__main__":
    phish, legit, ph_hosts, lg_hosts = load_urls()
    print("urls:", len(phish), "phishing,", len(legit), "normal,", len(set(ph_hosts)), "distinct phishing hosts")
    url_m, url_g = train_and_eval("url", phish + legit, [1] * len(phish) + [0] * len(legit), ph_hosts + lg_hosts,
                                  ["phishing-db"] * len(phish) + ["tranco"] * len(legit), F.url_ids, F.URL_BUCKETS, F.URL_LEN)
    print("URL", url_m)

    spam, ham = load_sms()
    indian = indian_samples.generate()
    texts = spam + ham + [t for t, _, _ in indian]
    labels = [1] * len(spam) + [0] * len(ham) + [l for _, l, _ in indian]
    groups = list(range(len(spam) + len(ham))) + [g for _, _, g in indian]   # each UCI message is its own group
    sources = ["uci"] * (len(spam) + len(ham)) + ["indian"] * len(indian)
    print("messages: uci", len(spam) + len(ham), "indian", len(indian), "from", len({g for _, _, g in indian}), "templates")
    msg_m, msg_g = train_and_eval("msg", texts, labels, groups, sources, F.msg_ids, F.MSG_BUCKETS, F.MSG_LEN, target_precision=0.98)
    print("MSG", msg_m)

    metrics = dict(trained=time.strftime("%Y-%m-%d"), url=url_m, message=msg_m, sources=dict(
        url_positive="Phishing.Database ACTIVE links (a public aggregate that includes PhishTank reports)",
        url_negative="Tranco top sites, with generic paths added",
        message="UCI SMS Spam Collection + generated Indian scam and normal messages (English, Hinglish, Hindi, Telugu)",
        split="Held out by group: whole hosts for URLs, whole message templates for the Indian messages."))
    json.dump(metrics, open(f"{OUT}/metrics.json", "w"), indent=2)
    json.dump(dict(url=url_g, message=msg_g), open(f"{OUT}/golden.json", "w"), ensure_ascii=False)
