package com.jobs.jobhub.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;

// Row numbers show how many accounts there are and invite guessing, so a browser gets a code for each one instead.
// This comes on top of the ownership checks and does not replace them.
@Component
public class PublicIds {
    public enum Kind { MEMBER, SEARCH }

    private final SecretKeySpec key;

    public PublicIds(SecretKey signingKey) throws GeneralSecurityException {
        var digest = MessageDigest.getInstance("SHA-256");
        digest.update("public ids".getBytes(StandardCharsets.UTF_8));
        key = new SecretKeySpec(Arrays.copyOf(digest.digest(signingKey.getEncoded()), 16), "AES");
    }

    public String of(Kind kind, long id) {
        // One block, which holds the kind and the number.
        byte[] block = ByteBuffer.allocate(16).putLong(kind.ordinal()).putLong(id).array();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(run(Cipher.ENCRYPT_MODE, block));
    }

    // A guessed or changed code is unknown, and so is the code of another kind.
    public long read(Kind kind, String code) {
        try {
            byte[] block = Base64.getUrlDecoder().decode(code);
            if (block.length == 16) {
                var plain = ByteBuffer.wrap(run(Cipher.DECRYPT_MODE, block));
                if (plain.getLong() == kind.ordinal()) return plain.getLong();
            }
        } catch (IllegalArgumentException notACode) {
            // Same answer as for an unknown code.
        }
        throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    private byte[] run(int mode, byte[] block) {
        try {
            var cipher = Cipher.getInstance("AES/ECB/NoPadding");
            cipher.init(mode, key);
            return cipher.doFinal(block);
        } catch (GeneralSecurityException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
