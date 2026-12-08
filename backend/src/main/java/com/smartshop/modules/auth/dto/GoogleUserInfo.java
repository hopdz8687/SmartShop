package com.smartshop.modules.auth.dto;

public record GoogleUserInfo(
    String sub,
    String email,
    boolean emailVerified,
    String name,
    String picture
) {
}
