# Sample key attestation chains

Certificate chains copied from Google's
[android-key-attestation](https://github.com/google/android-key-attestation) test data
(`src/test/resources/pem`), licensed under the Apache License 2.0.

- `tee_cert0..3.pem`: an EC key attested in a TEE, rooted in Google's RSA attestation root.
- `testroot_strongbox_cert0..3.pem`: a StrongBox key whose chain links correctly but ends in a test
  root, not a Google root. Used to check that an untrusted root is rejected.
