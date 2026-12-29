package com.autoops.monitoring;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;

@Component
public class MonitorSecrets {
    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public MonitorSecrets(@Value("${app.engine.secret-key}") String encoded) {
        byte[] bytes = Base64.getDecoder().decode(encoded);
        if (bytes.length != 0 && bytes.length != 32) throw new IllegalArgumentException("Expected a 256-bit monitor key");
        key = bytes.length == 0 ? null : new SecretKeySpec(bytes,"AES");
    }

    public byte[] seal(UUID id, String url, String token) {
        if (key == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Monitoring key is not configured");
        byte[] nonce = new byte[12];
        random.nextBytes(nonce);
        byte[] encrypted = crypt(Cipher.ENCRYPT_MODE,id,url,nonce,token.getBytes(StandardCharsets.UTF_8));
        return ByteBuffer.allocate(12+encrypted.length).put(nonce).put(encrypted).array();
    }

    String open(UUID id, String url, byte[] value) {
        if (value == null) return null;
        var bytes = ByteBuffer.wrap(value);
        byte[] nonce = new byte[12];
        bytes.get(nonce);
        byte[] encrypted = new byte[bytes.remaining()];
        bytes.get(encrypted);
        return new String(crypt(Cipher.DECRYPT_MODE,id,url,nonce,encrypted),StandardCharsets.UTF_8);
    }

    private byte[] crypt(int mode, UUID id, String url, byte[] nonce, byte[] value) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode,key,new GCMParameterSpec(128,nonce));
            cipher.updateAAD((id.toString()+url).getBytes(StandardCharsets.UTF_8));
            return cipher.doFinal(value);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Monitor credential unavailable");
        }
    }
}
