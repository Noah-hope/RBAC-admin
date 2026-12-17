package com.rbac2.unified.infrastructure.security;

import com.rbac2.unified.infrastructure.persistence.entity.UserEntity;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Collection;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 共享密文格式为 12 字节随机 IV 和带认证标签的 AES-GCM 密文。 */
@Component
public final class ProtectedData {
  private final SecureRandom random = new SecureRandom();
  private final SecretKeySpec aes;
  private final SecretKeySpec signing;

  /** 从部署环境加载两把独立的 256 位密钥。 */
  public ProtectedData(
      @Value("${rbac.aes-key}")
      String encryptionKey,
      @Value("${rbac.mac-key}")
      String macKey) {
    aes = new SecretKeySpec(Base64.getDecoder().decode(encryptionKey), "AES");
    signing = new SecretKeySpec(Base64.getDecoder().decode(macKey), "HmacSHA256");
    if (aes.getEncoded().length != 32 || signing.getEncoded().length != 32
        || MessageDigest.isEqual(aes.getEncoded(), signing.getEncoded())) {
      throw new IllegalArgumentException("需分别配置独立的 32 字节加密和签名密钥");
    }
  }

  /** 加密姓名或电话，每次使用独立随机数。 */
  public byte[] encrypt(String text) {
    byte[] iv = new byte[12];
    random.nextBytes(iv);
    byte[] encrypted = crypt(Cipher.ENCRYPT_MODE, iv, text.getBytes(StandardCharsets.UTF_8));
    return ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array();
  }

  /** 验证并解密字段。 */
  public String decrypt(byte[] data) {
    ByteBuffer bytes = ByteBuffer.wrap(data);
    byte[] iv = new byte[12];
    bytes.get(iv);
    byte[] encrypted = new byte[bytes.remaining()];
    bytes.get(encrypted);
    return new String(crypt(Cipher.DECRYPT_MODE, iv, encrypted), StandardCharsets.UTF_8);
  }

  private byte[] crypt(int mode, byte[] iv, byte[] input) {
    try {
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(mode, aes, new GCMParameterSpec(128, iv));
      return cipher.doFinal(input);
    } catch (GeneralSecurityException error) {
      throw new IllegalStateException("用户资料加解密失败", error);
    }
  }

  /** 将标识、部门、账号、凭据摘要、状态与两段密文绑定。 */
  public byte[] profile(UserEntity user) {
    Mac mac = mac("profile", user.getId());
    mac.update(number(user.getDepartmentId()));
    field(mac, user.getUsername().getBytes(StandardCharsets.UTF_8));
    field(mac, user.getPasswordHash().getBytes(StandardCharsets.UTF_8));
    field(mac, user.getStatus().name().getBytes(StandardCharsets.UTF_8));
    field(mac, user.getNameCiphertext());
    field(mac, user.getPhoneCiphertext());
    return mac.doFinal();
  }

  /** 签名用户的直接角色集合。 */
  public byte[] roles(Long user, Collection<Long> ids) {
    return relation("user-role", user, ids);
  }

  /** 签名角色的直接权限集合。 */
  public byte[] permissions(Long role, Collection<Long> ids) {
    return relation("role-permission", role, ids);
  }

  /** 签名不一致时中止加载。 */
  public void verify(byte[] stored, byte[] actual) {
    if (!MessageDigest.isEqual(stored, actual)) {
      throw new IllegalStateException("数据完整性校验失败");
    }
  }

  private byte[] relation(String label, Long id, Collection<Long> ids) {
    Mac mac = mac(label, id);
    ids.stream().distinct().sorted().forEach(value -> mac.update(number(value)));
    return mac.doFinal();
  }

  private Mac mac(String label, Long id) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(signing);
      field(mac, label.getBytes(StandardCharsets.UTF_8));
      mac.update(number(id));
      return mac;
    } catch (GeneralSecurityException error) {
      throw new IllegalStateException("无法生成完整性签名", error);
    }
  }

  private void field(Mac mac, byte[] value) {
    mac.update(number(value.length));
    mac.update(value);
  }

  private byte[] number(long value) {
    return ByteBuffer.allocate(Long.BYTES).putLong(value).array();
  }
}
