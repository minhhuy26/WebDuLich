package com.dulich.ticketmanagement.dto;
import java.time.*;
import java.math.BigDecimal;
import jakarta.validation.constraints.*;
import com.dulich.ticketmanagement.entity.*;
import com.dulich.ticketmanagement.entity.enums.*;
import org.springframework.format.annotation.DateTimeFormat;
public class RegistrationDto {
    @NotBlank @Size(min=3,max=50)
    private String username;
    public String getUsername(){return username;}
    public void setUsername(String v){username=v;}
    @NotBlank @Size(min=6,max=100)
    private String password;
    public String getPassword(){return password;}
    public void setPassword(String v){password=v;}
    @NotBlank @Size(max=100)
    private String fullName;
    public String getFullName(){return fullName;}
    public void setFullName(String v){fullName=v;}
    @NotBlank @Email @Size(max=100)
    private String email;
    public String getEmail(){return email;}
    public void setEmail(String v){email=v;}
    @Size(max=20)
    private String phone;
    public String getPhone(){return phone;}
    public void setPhone(String v){phone=v;}
    public User toEntity(){User result=new User();
        result.setUsername(username);
        result.setPassword(password);
        result.setFullName(fullName);
        result.setEmail(email);
        result.setPhone(phone);
        return result;
    }
}
