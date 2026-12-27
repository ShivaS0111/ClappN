package biz.craftline.server.feature.sellerpush;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import java.security.Security;
import java.util.Map;
import nl.martijndwars.webpush.Encoding;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class WebPushSender {
    private final String key;
    private final PushService service;
    private final ObjectMapper mapper;
    private final CloseableHttpClient client = HttpClients.custom().disableRedirectHandling().disableAutomaticRetries()
            .setDefaultRequestConfig(RequestConfig.custom().setConnectTimeout(4000).setSocketTimeout(6000)
                    .setConnectionRequestTimeout(4000).build()).build();

    WebPushSender(@Value("${app.push.public-key:}") String publicKey,
                  @Value("${app.push.private-key:}") String secret,
                  @Value("${app.push.subject:}") String subject, ObjectMapper mapper) throws Exception {
        this.mapper = mapper;
        if (publicKey.isBlank() || secret.isBlank() || subject.isBlank()) {
            key = "";
            service = null;
        } else {
            Security.addProvider(new BouncyCastleProvider());
            service = new PushService(publicKey, secret, subject);
            key = publicKey;
        }
    }

    String publicKey() { return key; }

    int send(String endpoint, String publicKey, String auth, Map<String, Object> message) throws Exception {
        if (service == null || !SellerPushController.allowedEndpoint(endpoint)) return 400;
        var request = prepare(endpoint, publicKey, auth, message);
        try (var result = client.execute(request)) {
            return result.getStatusLine().getStatusCode();
        }
    }

    org.apache.http.client.methods.HttpPost prepare(String endpoint, String publicKey, String auth,
                                                    Map<String,Object> message) throws Exception {
        Notification notification = new Notification(endpoint, publicKey, auth, mapper.writeValueAsBytes(message), 600);
        var request = service.preparePost(notification, Encoding.AES128GCM);
        request.setHeader("Urgency", "high");
        return request;
    }

    @PreDestroy
    void close() throws java.io.IOException { client.close(); }
}
