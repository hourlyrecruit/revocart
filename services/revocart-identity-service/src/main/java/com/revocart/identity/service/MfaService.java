package com.revocart.identity.service;

import java.util.List;

public interface MfaService {

    String generateSecret();

    boolean verifyCode(String secret, String code);

    List<String> generateRecoveryCodes(int count);

    boolean verifyRecoveryCode(String rawCode, String storedHash);

    String hashRecoveryCode(String rawCode);
}
