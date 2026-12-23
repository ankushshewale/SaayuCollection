# Trusting the phone's certificate on your MacBook

The laptop view only works over HTTPS. Your phone makes its own certificate authority; its private key stays in the
phone's secure hardware. Your MacBook has to be told once to trust that authority. **You do this yourself**; it asks
for your Mac password. Never click past a browser warning instead.

The authority can only vouch for home network addresses (10.x, 172.16–31.x, 192.168.x, 169.254.x, 127.x) and
`localhost`, never for a website name. The demo app and the real app each have their own authority.

## Once

1. On the phone: Home, gear, turn on **Use on a laptop**, then **Save certificate file** and save it to Downloads.
2. Move `saayu-laptop.crt` to the Mac's Downloads folder by USB cable, or with `adb` if the phone is connected for
   debugging (cable or wireless):

   ```bash
   adb pull /sdcard/Download/saayu-laptop.crt ~/Downloads/
   ```

3. Check the fingerprint. **Every pair must match the one on the phone's screen.** If not, delete the file and stop.

   ```bash
   openssl x509 -in ~/Downloads/saayu-laptop.crt -noout -fingerprint -sha256
   ```

4. Trust it for websites (SSL) only, for your user only:

   ```bash
   security add-trusted-cert -r trustRoot -p ssl -k ~/Library/Keychains/login.keychain-db ~/Downloads/saayu-laptop.crt
   ```

5. Quit and reopen Chrome or Safari, open the `https://` address the phone shows, then on the phone tap
   **Scan to sign in** and Approve. (Firefox keeps its own trust list and is not covered.)

## Removing it (after Replace certificate, a lost phone, or when you stop using this)

List the Saayu certificates and note each SHA-1 value:

```bash
security find-certificate -a -c "Saayu laptop view" -Z ~/Library/Keychains/login.keychain-db | grep SHA-1
```

Delete one, with its trust setting (put the value in place of `HASH`):

```bash
security delete-certificate -Z HASH -t ~/Library/Keychains/login.keychain-db
```

## What happens by itself

- The phone's address changes: the phone makes a new server certificate. Nothing to do on the Mac; open the new address.
- The server certificate lasts 90 days and is renewed with 30 left. The authority lasts 5 years.
- **Replace certificate** on the phone makes a new authority. Remove the old one and trust the new one.
