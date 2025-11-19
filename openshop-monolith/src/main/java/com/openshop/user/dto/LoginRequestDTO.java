package com.openshop.user.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class LoginRequestDTO {

    private String username;  // Optional: provide username for login
    private String email;     // Optional: provide email for login
    private String password;  // Required: user password
}
