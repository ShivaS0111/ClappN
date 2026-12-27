# Seller browser alerts

## Enable delivery

1. Deploy the backend with Flyway V54 on MySQL. The migration account needs permission to create triggers on orders, payment_info and booking_details. The trigger definer must retain access to the queue, devices and referenced tables. Verify the migration in staging before rolling it out.
2. Configure the same stable VAPID key pair on all backend instances. Store the private key in the deployment secret manager. Set APP_PUSH_PUBLIC_KEY to the uncompressed P-256 public point encoded as unpadded base64url and APP_PUSH_PRIVATE_KEY to its 32-byte private value encoded the same way. APP_PUSH_SUBJECT should be a monitored mailto: address. The sender stays disabled when any setting is missing. Use a standard Web Push key generator in a trusted environment. Rotating the keys requires browsers to subscribe again.
3. Serve the dashboard at an HTTPS origin or localhost. Serve /seller-push.js directly as JavaScript and allow the service worker scope /seller-push/. The worker does not cache dashboard pages or intercept API calls. Allow outbound HTTPS to fcm.googleapis.com, updates.push.services.mozilla.com and web.push.apple.com for the supported providers. Do not log subscription bodies, endpoints, secrets or authorization headers.
4. In a signed-in seller workspace, open the bell and choose **Enable browser alerts**. Allow site notifications. The subscription follows the chosen business and store, or the accessible stores of that business when all stores are selected. **Switch alerts here** replaces the registration on this browser. **Turn off browser alerts** and sign-out remove the local binding. A device registration expires after 30 days. Reopen the bell and enable again to renew.

## Local development

The dev profile optionally imports .local-private/push.properties relative to the backend working directory. Start from ClappN to use it. Keep this directory private and outside version control. Configure app.push.public-key, app.push.private-key and app.push.subject there. Chrome permission and registration are specific to the dashboard origin, including its port.

## Verify

Use a temporary seller with booking.read and order.read and a separate customer session. Create an order while the seller tab is in the background and a booking after closing the seller tab without signing out. Verify each system notification and follow it to the expected list. Verify that an unrelated store and revoked permissions produce no delivery. Disable alerts, sign out, restore the original site permission and remove the temporary records.

## Operations

V54 records new orders, order status and payment changes, new bookings and status or schedule changes. Writes and queued deliveries share the same transaction. The server checks current store access and permissions before sending. It leases due rows every 1.5 seconds, retries transient failures up to five attempts, drops work older than ten minutes and deletes registrations on HTTP 404 or 410. A successful push-provider response alone does not prove that the operating system displayed an alert.

Notifications contain a resource type, numeric identifiers and change type. The dashboard bell reads the saved V55 inbox at `/api/me/seller-notifications` while visible. Browser push needs browser and OS permission, provider connectivity and background delivery support. A closed dashboard tab is supported by design. Delivery with the browser process fully shut down depends on the platform.

