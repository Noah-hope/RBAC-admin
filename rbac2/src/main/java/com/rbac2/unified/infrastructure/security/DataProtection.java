package com.rbac2.unified.infrastructure.security;

import static java.nio.charset.StandardCharsets.UTF_8;

import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.service.port.auth.gateway.ProfileProtection;
import com.rbac2.unified.service.shared.ProtectedDataFailure;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collection;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 结构化实现的 AES-GCM 加密和 HMAC-SHA256 完整性校验。 */
@Component
public class DataProtection implements ProfileProtection<UserAccount> {
  private static final int NONCE_SIZE = 12;
  private final SecureRandom random = new SecureRandom();
  private final SecretKeySpec encryptionKey;
  private final SecretKeySpec integrityKey;

  /** 凭据由部署配置提供，独立派生加密与签名密钥。 */
  public DataProtection(@Value("${rbac.data-protection.key:${RBAC2_DATA_KEY:}}") String configuredKey) {
    byte[] key = Base64.getDecoder().decode(configuredKey);
    if (key.length != 32) {
      throw new IllegalArgumentException("RBAC2_DATA_KEY 必须是 Base64 编码的 32 字节密钥。");
    }
    SecretKeySpec master = new SecretKeySpec(key, "HmacSHA256");
    encryptionKey = new SecretKeySpec(mac(master, "rbac2-aes-gcm".getBytes(UTF_8)), "AES");
    integrityKey = new SecretKeySpec(mac(master, "rbac2-hmac-sha256".getBytes(UTF_8)), "HmacSHA256");
  }

  /** 密文前保存随机 GCM nonce，标签由 JCA 附加到密文。 */
  public byte[] encrypt(String scope, String value) {
    if (value == null) {
      return null;
    }
    byte[] nonce = new byte[NONCE_SIZE];
    random.nextBytes(nonce);
    byte[] ciphertext = cipher(Cipher.ENCRYPT_MODE, scope, nonce, value.getBytes(UTF_8));
    return ByteBuffer.allocate(nonce.length + ciphertext.length).put(nonce).put(ciphertext).array();
  }

  /** 将指定用途的密文解密，认证失败按数据完整性异常处理。 */
  public String decrypt(String scope, byte[] ciphertext) {
    if (ciphertext == null) {
      return null;
    }
    if (ciphertext.length < NONCE_SIZE + 16) {
      throw new ProtectedDataFailure();
    }
    return new String(cipher(Cipher.DECRYPT_MODE, scope, Arrays.copyOf(ciphertext, NONCE_SIZE),
        Arrays.copyOfRange(ciphertext, NONCE_SIZE, ciphertext.length)), UTF_8);
  }

  /** 加密审计里的用户姓名快照，支持读取历史明文快照。 */
  public String auditName(String name) {
    return "aes:" + encode(encrypt("audit-name", name));
  }

  /** 授权读取历史快照前解密。 */
  public String readAuditName(String stored) {
    return stored.startsWith("aes:")
        ? decrypt("audit-name", Base64.getDecoder().decode(stored.substring(4))) : stored;
  }

  /** 保存用户资料的密文与签名，兼容列清除原姓名。 */
  @Override
  public void protect(UserAccount user, String name, String phone) {
    user.setNameCiphertext(encrypt("user-name", name));
    user.setPhoneCiphertext(encrypt("user-phone", phone));
    user.setName("");
    signProfile(user);
  }

  /** 管理员修改账号资料或状态后更新完整性签名。 */
  @Override
  public void signProfile(UserAccount user) {
    user.setProfileMac(profileMac(user));
  }

  /** 读取姓名前验证用户资料。 */
  @Override
  public String name(UserAccount user) {
    verify(user.getProfileMac(), profileMac(user));
    return decrypt("user-name", user.getNameCiphertext());
  }

  /** 读取手机号前验证用户资料。 */
  @Override
  public String phone(UserAccount user) {
    verify(user.getProfileMac(), profileMac(user));
    return decrypt("user-phone", user.getPhoneCiphertext());
  }

  /** 授权关联以主体和稳定排序后的 ID 集合计算签名。 */
  public byte[] relationMac(String scope, long id, Collection<Long> values) {
    return mac(integrityKey, (scope + ":" + id + ":" + values.stream().distinct().sorted().toList()).getBytes(UTF_8));
  }

  /** 使用常量时间比较校验签名。 */
  public void verify(byte[] actual, byte[] expected) {
    if (actual == null || !MessageDigest.isEqual(actual, expected)) {
      throw new ProtectedDataFailure();
    }
  }

  private byte[] profileMac(UserAccount user) {
    String[] parts = {user.getName(), user.getUsername(), String.valueOf(user.getDepartmentId()), user.getStatus(),
        user.getPasswordHash(), String.valueOf(user.getDeletedAt()), encode(user.getNameCiphertext()),
        encode(user.getPhoneCiphertext())};
    StringBuilder value = new StringBuilder("user-profile:");
    for (String part : parts) {
      value.append(part.length()).append(':').append(part);
    }
    return mac(integrityKey, value.toString().getBytes(UTF_8));
  }

  private String encode(byte[] value) {
    return value == null ? "-" : Base64.getEncoder().encodeToString(value);
  }

  private byte[] cipher(int mode, String scope, byte[] nonce, byte[] input) {
    try {
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(mode, encryptionKey, new GCMParameterSpec(128, nonce));
      cipher.updateAAD(scope.getBytes(UTF_8));
      return cipher.doFinal(input);
    } catch (GeneralSecurityException failure) {
      throw new ProtectedDataFailure(failure);
    }
  }

  private static byte[] mac(SecretKeySpec key, byte[] input) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(key);
      return mac.doFinal(input);
    } catch (GeneralSecurityException failure) {
      throw new ProtectedDataFailure(failure);
    }
  }
}
