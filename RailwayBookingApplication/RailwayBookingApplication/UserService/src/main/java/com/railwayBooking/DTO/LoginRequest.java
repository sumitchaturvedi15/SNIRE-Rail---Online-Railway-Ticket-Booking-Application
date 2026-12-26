package com.railwayBooking.DTO;

public class LoginRequest {

    private String userNameEmail;
    private String password;

    public LoginRequest() {
    }

    public LoginRequest(String userNameEmail, String password) {
        this.userNameEmail = userNameEmail;
        this.password = password;
    }

    public String getUserNameEmail() {
        return userNameEmail;
    }

    public void setUserNameEmail(String userNameEmail) {
        this.userNameEmail = userNameEmail;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}
