# Training the scam models

Needs Docker. About 15 minutes the first time (downloads about 90 MB of public data and builds a TensorFlow image).

```sh
./fetch_data.sh                              # UCI SMS Spam, Phishing.Database links, Tranco top sites
docker build -t tokito-ml .
docker run --rm -v "$PWD:/ml" tokito-ml python train.py
cp out/url.tflite out/msg.tflite out/metrics.json ../app/src/main/assets/models/phish/
cp out/golden.json ../app/src/test/resources/phish_golden.json
```

`features.py` hashes text into ids; `PhishTokens` in the app does the same, and `PhishTokensTest` replays `golden.json` to prove it.
The models are a hashed n-gram embedding, a masked mean, and two small dense layers. Results are in `out/metrics.json`.
