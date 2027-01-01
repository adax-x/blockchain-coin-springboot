package com.example.blockchain.crypto;

import com.example.blockchain.common.Constants;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * 密码学工具：SHA-256 哈希、RSA 密钥生成与编解码、签名验签、地址派生、规范化串与哈希计算。
 */
public final class CryptoUtils {

    private CryptoUtils() {
    }

    /**
     * 对字符串做 SHA-256，返回 64 位十六进制小写摘要。
     */
    public static String sha256Hex(String input) {
        return sha256Hex(input.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 对字节数组做 SHA-256，返回 64 位十六进制小写摘要。
     */
    public static String sha256Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(data);
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b & 0xff));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    /**
     * 生成 RSA 2048 密钥对。
     */
    public static KeyPair generateKeyPair() {
        try {
            KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
            kpg.initialize(Constants.RSA_KEY_SIZE);
            return kpg.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("RSA 不可用", e);
        }
    }

    /**
     * 公钥编码为 Base64（X.509）。
     */
    public static String encodePublicKey(PublicKey publicKey) {
        return Base64.getEncoder().encodeToString(publicKey.getEncoded());
    }

    /**
     * 私钥编码为 Base64（PKCS#8）。
     */
    public static String encodePrivateKey(PrivateKey privateKey) {
        return Base64.getEncoder().encodeToString(privateKey.getEncoded());
    }

    /**
     * 从 Base64（X.509）解码公钥。
     */
    public static PublicKey decodePublicKey(String base64) {
        try {
            byte[] bytes = Base64.getDecoder().decode(base64);
            KeyFactory kf = KeyFactory.getInstance("RSA");
            return kf.generatePublic(new X509EncodedKeySpec(bytes));
        } catch (Exception e) {
            throw new IllegalArgumentException("公钥解析失败", e);
        }
    }

    /**
     * 从 Base64（PKCS#8）解码私钥。
     */
    public static PrivateKey decodePrivateKey(String base64) {
        try {
            byte[] bytes = Base64.getDecoder().decode(base64);
            KeyFactory kf = KeyFactory.getInstance("RSA");
            return kf.generatePrivate(new PKCS8EncodedKeySpec(bytes));
        } catch (Exception e) {
            throw new IllegalArgumentException("私钥解析失败", e);
        }
    }

    /**
     * 由 RSA 私钥（CRT 结构）派生对应公钥。
     */
    public static PublicKey derivePublicKey(PrivateKey privateKey) {
        try {
            if (privateKey instanceof RSAPrivateCrtKey rsa) {
                KeyFactory kf = KeyFactory.getInstance("RSA");
                return kf.generatePublic(new RSAPublicKeySpec(rsa.getModulus(), rsa.getPublicExponent()));
            }
            throw new IllegalArgumentException("私钥不是 CRT 结构，无法派生公钥");
        } catch (Exception e) {
            throw new IllegalArgumentException("由私钥派生公钥失败", e);
        }
    }

    /**
     * 由公钥派生账户地址：对公钥原始字节（X.509 DER）做 SHA-256，取 64 位十六进制并加 0x 前缀。
     */
    public static String deriveAddress(PublicKey publicKey) {
        return Constants.ADDRESS_PREFIX + sha256Hex(publicKey.getEncoded());
    }

    /**
     * 用私钥对消息签名，返回 Base64 签名（SHA256withRSA）。
     */
    public static String sign(String message, PrivateKey privateKey) {
        try {
            Signature sig = Signature.getInstance(Constants.SIGNATURE_ALGORITHM);
            sig.initSign(privateKey);
            sig.update(message.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(sig.sign());
        } catch (Exception e) {
            throw new IllegalStateException("签名失败", e);
        }
    }

    /**
     * 验签。任何解析或校验异常都视为验签失败。
     */
    public static boolean verify(String message, String signatureBase64, PublicKey publicKey) {
        try {
            Signature sig = Signature.getInstance(Constants.SIGNATURE_ALGORITHM);
            sig.initVerify(publicKey);
            sig.update(message.getBytes(StandardCharsets.UTF_8));
            return sig.verify(Base64.getDecoder().decode(signatureBase64));
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 交易规范化串：from|to|amount|nonce|timestamp|chainId。
     */
    public static String canonicalTransaction(String from, String to, long amount, long nonce, long timestamp, String chainId) {
        return String.join(Constants.FIELD_SEPARATOR,
                from, to,
                String.valueOf(amount),
                String.valueOf(nonce),
                String.valueOf(timestamp),
                chainId);
    }

    /**
     * 交易 ID = SHA-256(规范化串 + "|" + signature)，含签名。
     */
    public static String computeTxId(String canonical, String signatureBase64) {
        return sha256Hex(canonical + Constants.FIELD_SEPARATOR + signatureBase64);
    }

    /**
     * 区块头规范化串：height|previousHash|merkleRoot|timestamp|blockNonce|difficulty。
     */
    public static String canonicalBlockHeader(long height, String previousHash, String merkleRoot,
                                              long timestamp, long blockNonce, int difficulty) {
        return String.join(Constants.FIELD_SEPARATOR,
                String.valueOf(height),
                previousHash,
                merkleRoot,
                String.valueOf(timestamp),
                String.valueOf(blockNonce),
                String.valueOf(difficulty));
    }

    /**
     * 区块哈希 = SHA-256(区块头规范化串)。
     */
    public static String computeBlockHash(long height, String previousHash, String merkleRoot,
                                          long timestamp, long blockNonce, int difficulty) {
        return sha256Hex(canonicalBlockHeader(height, previousHash, merkleRoot, timestamp, blockNonce, difficulty));
    }
}
