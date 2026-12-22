package com.shopping_mall_api.dto.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserCreateDTO {
    @NotBlank(message = "name must not be blank")
    @Pattern(regexp = "^$|^[가-힣a-zA-Z](?:[가-힣a-zA-Z ]{0,28}[가-힣a-zA-Z])$",
            message = "Name must be 2~30 characters in Korean or English")
    private String signUpName;

    @Email
    @NotBlank(message = "email must not be blank")
    private String signUpEmail;

    @NotBlank(message = "logInPassword must not be blank")
    private String signUpPassword;

    @NotBlank(message = "phoneNumber must not be blank")
    @Pattern(regexp = "^$|010[0-9]{4}[0-9]{4}", message = "Phone number must be 010xxxxxxxx format")
    private String signUpPhoneNumber;

    @NotNull(message = "birthday must not be null")
    private LocalDate signUpBirthday;
}