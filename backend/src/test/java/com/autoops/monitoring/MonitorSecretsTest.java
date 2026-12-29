package com.autoops.monitoring;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class MonitorSecretsTest {
    @Test
    void ciphertextIsRandomizedAndBoundToDestinationAndMonitor() {
        byte[] key = new byte[32];
        new java.security.SecureRandom().nextBytes(key);
        var secrets = new MonitorSecrets(Base64.getEncoder().encodeToString(key));
        var id = UUID.randomUUID();
        var url = "https://example.com";
        var sealed = secrets.seal(id,url,"fixture");
        assertThat(secrets.open(id,url,sealed)).isEqualTo("fixture");
        assertThat(sealed).isNotEqualTo(secrets.seal(id,url,"fixture"));
        assertThatThrownBy(()->secrets.open(UUID.randomUUID(),url,sealed)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(()->secrets.open(id,url+"/other",sealed)).isInstanceOf(IllegalStateException.class);
    }
}
