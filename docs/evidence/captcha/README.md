# CAPTCHA Login Evidence

Captured on 2026-11-28 with ego-browser 2.2.1 against the temporary local API on port 8189 and Vite on port 5175. The API used the dedicated `stu_captcha_test_20261128` schema and Redis on port 16379.

`browser-review-results.json` records actual viewport measurements, image load width, focus order, and the wrong-answer refresh flow. Screenshots redact the challenge image after its natural width was measured so the answer is not stored in evidence. The review used an unknown synthetic identifier and a deliberately wrong answer; it does not claim successful password authentication.

The retained round script is `round-08-redacted-visual-review.mjs`. The production answer, challenge identifier, and real credentials are not recorded.
