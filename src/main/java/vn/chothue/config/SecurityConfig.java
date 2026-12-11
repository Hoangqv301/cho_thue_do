package vn.chothue.config;

import java.security.SecureRandom;
import java.util.HexFormat;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

/** Một tài khoản đăng nhập duy nhất, lấy từ biến môi trường ADMIN_USERNAME / ADMIN_PASSWORD. */
@Configuration
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService users(AppProperties p, PasswordEncoder enc) {
        String pw = p.getAdmin().getPassword();
        if (pw == null || pw.isBlank()) {
            pw = HexFormat.of().formatHex(new SecureRandom().generateSeed(6));
            log.warn("Chưa đặt ADMIN_PASSWORD – mật khẩu tạm cho lần chạy này: {}", pw);
        }
        return new InMemoryUserDetailsManager(
                User.withUsername(p.getAdmin().getUsername()).password(enc.encode(pw)).roles("ADMIN").build());
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, AppProperties p, UserDetailsService users) throws Exception {
        String cfgKey = p.getAdmin().getRememberMeKey();
        String rememberKey = cfgKey == null || cfgKey.isBlank()
                ? HexFormat.of().formatHex(new SecureRandom().generateSeed(16)) : cfgKey;
        http
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/css/**", "/js/**", "/icon.svg", "/manifest.webmanifest", "/sw.js", "/dang-nhap",
                                "/cron/**", "/actuator/health", "/error")
                        .permitAll()
                        .anyRequest().authenticated())
                .formLogin(f -> f.loginPage("/dang-nhap").defaultSuccessUrl("/", true).permitAll())
                .logout(l -> l.logoutUrl("/dang-xuat").logoutSuccessUrl("/dang-nhap?thoat"))
                .rememberMe(r -> r.key(rememberKey).userDetailsService(users).tokenValiditySeconds(60 * 60 * 24 * 30))
                .csrf(c -> c.ignoringRequestMatchers("/cron/**"));
        return http.build();
    }
}
