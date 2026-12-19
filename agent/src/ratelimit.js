/** Sliding-window limiter. check() returns 0 when allowed, else the seconds to wait. */
class RateLimiter {
  constructor(limit, windowMs, now = Date.now) {
    this.limit = limit; this.windowMs = windowMs; this.now = now; this.hits = new Map();
  }
  check(key) {
    const t = this.now();
    const recent = (this.hits.get(key) || []).filter((x) => t - x < this.windowMs);
    if (recent.length >= this.limit) {
      this.hits.set(key, recent);
      return Math.max(1, Math.ceil((recent[0] + this.windowMs - t) / 1000));
    }
    recent.push(t);
    this.hits.set(key, recent);
    return 0;
  }
}
module.exports = { RateLimiter };
