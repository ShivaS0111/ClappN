package biz.craftline.server.feature.sellerpush;

import biz.craftline.server.config.security.UserScopeContext;
import biz.craftline.server.config.security.UserScopeResolver;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import nl.martijndwars.webpush.Utils;
import org.apache.http.util.EntityUtils;
import org.bouncycastle.jce.interfaces.ECPrivateKey;
import org.bouncycastle.jce.interfaces.ECPublicKey;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SellerPushTest {
    private static final String ENDPOINT = "https://fcm.googleapis.com/fcm/send/test";

    @Test void onlyKnownHttpsPushProviders() {
        assertTrue(SellerPushController.allowedEndpoint(ENDPOINT));
        assertTrue(SellerPushController.allowedEndpoint("https://updates.push.services.mozilla.com/wpush/v2/test"));
        assertTrue(SellerPushController.allowedEndpoint("https://web.push.apple.com/test"));
        assertFalse(SellerPushController.allowedEndpoint("https://localhost/fcm/send/test"));
        assertFalse(SellerPushController.allowedEndpoint("http://fcm.googleapis.com/fcm/send/test"));
        assertFalse(SellerPushController.allowedEndpoint("https://fcm.googleapis.com:443/fcm/send/test"));
        assertFalse(SellerPushController.allowedEndpoint("https://fcm.googleapis.com.example.org/fcm/send/test"));
    }

    @Test void preparesEncryptedWebPushWithoutContactingAProvider() throws Exception {
        var generator = KeyPairGenerator.getInstance("EC", new BouncyCastleProvider());
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        var server = generator.generateKeyPair();
        var client = generator.generateKeyPair();
        var encoder = Base64.getUrlEncoder().withoutPadding();
        var sender = new WebPushSender(encoder.encodeToString(Utils.encode((ECPublicKey) server.getPublic())),
                encoder.encodeToString(Utils.encode((ECPrivateKey) server.getPrivate())),
                "mailto:test@example.invalid", new ObjectMapper());
        try {
            var request = sender.prepare(ENDPOINT, encoder.encodeToString(Utils.encode((ECPublicKey) client.getPublic())),
                    encoder.encodeToString(new byte[16]), Map.of("kind", "booking"));
            assertEquals("aes128gcm", request.getFirstHeader("Content-Encoding").getValue());
            assertNotNull(request.getFirstHeader("Authorization"));
            assertTrue(EntityUtils.toByteArray(request.getEntity()).length > 80);
        } finally { sender.close(); }
    }

    @Test void checksFreshStorePermissionsAndRemovesGoneDevices() throws Exception {
        var scopes = mock(UserScopeResolver.class);
        var db = mock(JdbcTemplate.class);
        var sender = mock(WebPushSender.class);
        var worker = new SellerPushWorker(db, scopes, sender);
        var item = new SellerPushWorker.Delivery(1,"device",7,"test@example.invalid",2,3,"booking",
                6,"new",ENDPOINT,"key","secret",true);
        var scope = UserScopeContext.builder().userId(7L).workspaceStoreIds(List.of(3L)).effectiveBusinessIds(List.of(2L));
        when(scopes.resolve(item.email(),3L,2L)).thenReturn(scope.permissions(Set.of("order.read")).build(),
                scope.permissions(Set.of("booking.read")).build());
        worker.deliver(item);
        verifyNoInteractions(sender);
        when(sender.send(eq(ENDPOINT),eq("key"),eq("secret"),anyMap())).thenReturn(410);
        worker.deliver(item);
        verify(db).update("DELETE FROM seller_push_device WHERE id=?", "device");
    }
}
