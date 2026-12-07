package ph.kapengbarako.web;

import org.springframework.stereotype.Controller;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class LoginPageController {
    @GetMapping("/login")
    public String loginPage(Authentication authentication) {
        if (authentication != null && authentication.isAuthenticated() && !(authentication instanceof AnonymousAuthenticationToken))
            return "redirect:/owner.html?splash=1";
        return "forward:/login.html";
    }

    @GetMapping("/staff-login")
    public String staffLoginPage(Authentication authentication) {
        if (authentication != null && authentication.isAuthenticated() && !(authentication instanceof AnonymousAuthenticationToken))
            return "redirect:/owner.html?splash=1";
        return "forward:/staff-login.html";
    }
}
