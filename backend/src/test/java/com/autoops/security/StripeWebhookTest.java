package com.autoops.security;

import com.autoops.billing.StripePayments;
import com.autoops.exception.ValidationException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StripeWebhookTest {
    private static final String TEST_SECRET = "whsec_unit_test_only";
    private final StripePayments stripe = new StripePayments(
            "sk_test_unit_test_only", TEST_SECRET, "http://localhost:5173", "", new ObjectMapper());

    @Test
    void acceptsOnlySignedMatchingModeEvents() throws Exception {
        String body = """
                {"id":"evt_test","object":"event","type":"customer.subscription.updated","livemode":false,
                "data":{"object":{"id":"sub_test","object":"subscription","customer":"cus_test"}}}
                """;
        String header = sign(body);
        assertThat(stripe.webhookCustomer(bytes(body), header)).isEqualTo("cus_test");
        assertThatThrownBy(() -> stripe.webhookCustomer(bytes(body.replace("cus_test", "cus_other")), header))
                .isInstanceOf(ValidationException.class);
        var otherMode = body.replace("false", "true");
        String otherModeHeader = sign(otherMode);
        assertThatThrownBy(() -> stripe.webhookCustomer(bytes(otherMode), otherModeHeader))
                .isInstanceOf(ValidationException.class);
    }

    private static String sign(String body) throws Exception {
        long now = Instant.now().getEpochSecond();
        var mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(bytes(TEST_SECRET), "HmacSHA256"));
        return "t=" + now + ",v1=" + HexFormat.of().formatHex(mac.doFinal(bytes(now + "." + body)));
    }

    private static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }
}
