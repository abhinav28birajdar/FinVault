package com.finvault;

import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.*;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@SpringBootApplication(
  exclude = org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration.class
)
@EnableScheduling
public class Bank {

  public static void main(String[] args) {
    SpringApplication.run(Bank.class, args);
  }

  @Bean
  BCryptPasswordEncoder encoder() {
    return new BCryptPasswordEncoder();
  }

  @Bean
  SecurityFilterChain security(HttpSecurity h) throws Exception {
    return h
      .csrf(c -> c.disable())
      .exceptionHandling(e ->
        e.authenticationEntryPoint((req, res, err) -> res.sendError(401))
      )
      .authorizeHttpRequests(a ->
        a
          .requestMatchers("/api/auth/**")
          .permitAll()
          .requestMatchers("/api/**")
          .access((auth, ctx) -> {
            var session = ctx.getRequest().getSession(false);
            return new org.springframework.security.authorization.AuthorizationDecision(
              session != null && session.getAttribute("email") != null
            );
          })
          .anyRequest()
          .permitAll()
      )
      .build();
  }
}
