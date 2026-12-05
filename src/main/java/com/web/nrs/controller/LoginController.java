package com.web.nrs.controller;

import com.web.nrs.entity.EmployeeEntity;
import com.web.nrs.entity.LoginEntity;
import com.web.nrs.model.LoginRequest;
import com.web.nrs.security.JwtUtil;
import com.web.nrs.service.EmployeeService;
import com.web.nrs.service.LoginService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Optional;

@AllArgsConstructor
@Controller
public class LoginController {

    private final AuthenticationManager authenticationManager;
    private final JwtUtil jwtUtil;
    private final LoginService loginService;
    private final EmployeeService employeeService;


    @GetMapping("/login")
    public String loginPage() {

        return "login";
    }

    @PostMapping("/login/auth")
    public @ResponseBody ResponseEntity loginAuthentication(@RequestBody LoginRequest loginRequest, HttpServletResponse response) {
        Authentication auth = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        loginRequest.getUsername(),
                        loginRequest.getPassword()
                )
        );
        Optional<LoginEntity> user = loginService.findByUsername(loginRequest.getUsername());
        Optional<EmployeeEntity> employeeEntity = employeeService.getEmployeeByEmailId(loginRequest.getUsername());

        Long companyId = user.map(LoginEntity::getCompanyId).orElse(null);
        if ((companyId == null || companyId <= 0) && employeeEntity.isPresent()) {
            companyId = employeeEntity.get().getCompanyId();
        }
        if (companyId == null || companyId <= 0) {
            companyId = 1L;
        }

        String token = jwtUtil.generateToken(loginRequest.getUsername(), user.get().getUserRoles(), employeeEntity, companyId);
        if (token != null) {
            // Set token as HttpOnly cookie
            Cookie cookie = new Cookie("jwtToken", token);
            cookie.setHttpOnly(true);
            cookie.setSecure(true); // true if using HTTPS
            cookie.setPath("/");    // accessible to entire app
            cookie.setMaxAge(24 * 60 * 60); // 1 day
            response.addCookie(cookie);
            return ResponseEntity.ok("Login successful");
        } else {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Invalid credentials");
        }

    }

    @GetMapping("/logout")
    public String logoutUser(HttpServletResponse response) {
        Cookie cookie = new Cookie("jwtToken", null);
        cookie.setHttpOnly(true);
        cookie.setSecure(true);     // must match original
        cookie.setPath("/");        // must match original
        cookie.setMaxAge(0);        // 🔴 delete immediately
        response.addCookie(cookie);
        return "redirect:/login";
    }

    private final com.web.nrs.service.EmailService emailService;

    @PostMapping("/forgot-password")
    public @ResponseBody ResponseEntity<?> forgotPassword(@RequestBody java.util.Map<String, String> request, jakarta.servlet.http.HttpServletRequest httpRequest) {
        String email = request.get("email");
        try {
            String token = loginService.generatePasswordResetToken(email);
            if (token != null) {
                String appUrl = httpRequest.getRequestURL().toString().replace(httpRequest.getRequestURI(), httpRequest.getContextPath());
                String resetLink = appUrl + "/reset-password?token=" + token;
                
                // Send email asynchronously so the UI responds immediately without waiting for SMTP
                java.util.concurrent.CompletableFuture.runAsync(() -> {
                    try {
                        emailService.sendPasswordResetEmail(email, resetLink);
                    } catch (Exception e) {
                        System.err.println("Async Email Send Failed: " + e.getMessage());
                    }
                });
                
                return ResponseEntity.ok("Password reset link sent to your email.");
            } else {
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body("User not found with this email.");
            }
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error processing request: " + e.getMessage());
        }
    }

    @GetMapping("/reset-password")
    public String showResetPasswordPage(@org.springframework.web.bind.annotation.RequestParam("token") String token, org.springframework.ui.Model model) {
        if (loginService.validatePasswordResetToken(token)) {
            model.addAttribute("token", token);
            return "resetPassword";
        } else {
            model.addAttribute("error", "Invalid or expired password reset token.");
            return "login";
        }
    }

    @PostMapping("/reset-password")
    public @ResponseBody ResponseEntity<?> resetPassword(@RequestBody java.util.Map<String, String> request) {
        String token = request.get("token");
        String newPassword = request.get("newPassword");
        try {
            loginService.updatePassword(token, newPassword);
            return ResponseEntity.ok("Password successfully updated.");
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(e.getMessage());
        }
    }

}
