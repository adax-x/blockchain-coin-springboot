package com.example.blockchain.crypto;

import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.PublicKey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CryptoUtilsTest {

    @Test
    void sha256HexKnownVector() {
        // SHA-256("") 的已知摘要
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                CryptoUtils.sha256Hex(""));
    }

    @Test
    void signAndVerifyRoundTrip() {
        KeyPair kp = CryptoUtils.generateKeyPair();
        String message = "from|to|100|0|1700000000000|chain";
        String signature = CryptoUtils.sign(message, kp.getPrivate());
        assertTrue(CryptoUtils.verify(message, signature, kp.getPublic()));
    }

    @Test
    void verifyFailsOnTamperedMessage() {
        KeyPair kp = CryptoUtils.generateKeyPair();
        String signature = CryptoUtils.sign("hello", kp.getPrivate());
        assertFalse(CryptoUtils.verify("hello!", signature, kp.getPublic()));
    }

    @Test
    void verifyFailsWithWrongKey() {
        KeyPair kp1 = CryptoUtils.generateKeyPair();
        KeyPair kp2 = CryptoUtils.generateKeyPair();
        String signature = CryptoUtils.sign("hello", kp1.getPrivate());
        assertFalse(CryptoUtils.verify("hello", signature, kp2.getPublic()));
    }

    @Test
    void addressDerivationDeterministic() {
        KeyPair kp = CryptoUtils.generateKeyPair();
        String a1 = CryptoUtils.deriveAddress(kp.getPublic());
        String a2 = CryptoUtils.deriveAddress(kp.getPublic());
        assertEquals(a1, a2);
        assertTrue(a1.startsWith("0x"));
        assertEquals(66, a1.length()); // 0x + 64 位十六进制
    }

    @Test
    void derivePublicKeyFromPrivateMatchesOriginal() {
        KeyPair kp = CryptoUtils.generateKeyPair();
        PublicKey derived = CryptoUtils.derivePublicKey(kp.getPrivate());
        assertEquals(CryptoUtils.encodePublicKey(kp.getPublic()), CryptoUtils.encodePublicKey(derived));
    }

    @Test
    void txIdDeterministicAndDependsOnSignature() {
        KeyPair kp = CryptoUtils.generateKeyPair();
        String canonical = CryptoUtils.canonicalTransaction(
                "0x" + "a".repeat(64), "0x" + "b".repeat(64), 100, 0, 1700000000000L, "chain");

        String sig = CryptoUtils.sign(canonical, kp.getPrivate());
        String txId1 = CryptoUtils.computeTxId(canonical, sig);
        String txId2 = CryptoUtils.computeTxId(canonical, sig);
        assertEquals(txId1, txId2);

        // 不同签名 -> 不同 txId
        String otherSig = CryptoUtils.sign(canonical, CryptoUtils.generateKeyPair().getPrivate());
        assertNotEquals(txId1, CryptoUtils.computeTxId(canonical, otherSig));
    }

    @Test
    void txIdDependsOnContent() {
        KeyPair kp = CryptoUtils.generateKeyPair();
        String c1 = CryptoUtils.canonicalTransaction("0x" + "a".repeat(64), "0x" + "b".repeat(64), 100, 0, 1700000000000L, "chain");
        String c2 = CryptoUtils.canonicalTransaction("0x" + "a".repeat(64), "0x" + "b".repeat(64), 101, 0, 1700000000000L, "chain");
        String sig1 = CryptoUtils.sign(c1, kp.getPrivate());
        String sig2 = CryptoUtils.sign(c2, kp.getPrivate());
        assertNotEquals(CryptoUtils.computeTxId(c1, sig1), CryptoUtils.computeTxId(c2, sig2));
    }
}
