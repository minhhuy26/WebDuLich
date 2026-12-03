package com.dulich.ticketmanagement.controller;

import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.dto.RegistrationDto;
import com.dulich.ticketmanagement.config.BookingAccess;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.exception.ResourceNotFoundException;
import com.dulich.ticketmanagement.service.UserAccountService;
import jakarta.validation.Valid;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class AuthController {

    private final UserAccountService accounts;
    private final BookingAccess bookingAccess;

    public AuthController(UserAccountService accounts, BookingAccess bookingAccess) {
        this.accounts = accounts;
        this.bookingAccess = bookingAccess;
    }

    @GetMapping("/login")
    public String showLoginForm(@RequestParam(value = "error", required = false) String error,
                                @RequestParam(value = "logout", required = false) String logout,
                                @RequestParam(value = "registered", required = false) String registered,
                                Model model) {
        if (error != null) {
            model.addAttribute("errorMessage", "Tên đăng nhập hoặc mật khẩu không chính xác!");
        }
        if (logout != null) {
            model.addAttribute("successMessage", "Bạn đã đăng xuất thành công khỏi hệ thống.");
        }
        if (registered != null) {
            model.addAttribute("successMessage", "Đăng ký tài khoản thành công! Vui lòng đăng nhập.");
        }
        return "auth/login";
    }

    @GetMapping("/register")
    public String showRegisterForm(Model model) {
        model.addAttribute("user", new User());
        return "auth/register";
    }

    @PostMapping("/register")
    public String processRegister(@Valid @ModelAttribute("user") RegistrationDto form,
                                  BindingResult bindingResult,
                                  @RequestParam(value = "confirmPassword", required = false) String confirmPassword,
                                  @RequestParam(value = "agreeTerms", defaultValue = "false") boolean agreeTerms,
                                  Model model) {
        User user=form.toEntity();
        var errors = accounts.registrationErrors(user, confirmPassword, agreeTerms);
        if (errors.username() != null) {
            bindingResult.rejectValue("username", "error.username", errors.username());
        }
        if (errors.email() != null) {
            bindingResult.rejectValue("email", "error.email", errors.email());
        }

        if (bindingResult.hasErrors() || errors.confirmation() != null || errors.terms() != null) {
            model.addAttribute("confirmPasswordError", errors.confirmation());
            model.addAttribute("agreeTermsError", errors.terms());
            model.addAttribute("confirmPassword", confirmPassword);
            model.addAttribute("agreeTerms", agreeTerms);
            return "auth/register";
        }

        accounts.registerTraveler(user);

        return "redirect:/login?registered=true";
    }

    // HIỂN THỊ TRANG ĐỔI MẬT KHẨU
    @GetMapping("/change-password")
    public String showChangePasswordForm(Model model) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return "redirect:/login";
        }
        model.addAttribute("currentUser", bookingAccess.currentUser());
        return "auth/change_password";
    }

    // TIẾP NHẬN XỬ LÝ ĐỔI MẬT KHẨU
    @PostMapping("/change-password")
    public String processChangePassword(@RequestParam("currentPassword") String currentPassword,
                                        @RequestParam("newPassword") String newPassword,
                                        @RequestParam("confirmPassword") String confirmPassword,
                                        RedirectAttributes redirectAttributes) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return "redirect:/login";
        }

        try {
            accounts.changePassword(auth.getName(), currentPassword, newPassword, confirmPassword);
            redirectAttributes.addFlashAttribute("successMessage", "Đổi mật khẩu thành công! Mật khẩu mới của bạn đã có hiệu lực.");
        } catch (ResourceNotFoundException ex) {
            return "redirect:/login";
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/change-password";
    }
}
