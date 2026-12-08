package com.smartshop.modules.auth.service;

import com.smartshop.modules.auth.dto.GoogleUserInfo;

public interface GoogleOAuthClient {

    GoogleUserInfo exchangeCodeAndVerifyIdToken(String code, String expectedNonce);
}
