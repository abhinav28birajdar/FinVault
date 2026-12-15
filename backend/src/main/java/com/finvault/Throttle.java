package com.finvault;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@ConditionalOnProperty(name = "bank.throttle", havingValue = "true")
class Throttle extends OncePerRequestFilter {

  final StringRedisTemplate redis;

  Throttle(StringRedisTemplate redis) {
    this.redis = redis;
  }

  @Override
  protected void doFilterInternal(
    HttpServletRequest req,
    HttpServletResponse res,
    FilterChain chain
  ) throws ServletException, IOException {
    if (req.getRequestURI().startsWith("/api/auth/")) {
      String key =
        "auth:" +
        req.getRemoteAddr() +
        ":" +
        System.currentTimeMillis() / 60000;
      try {
        long count = redis.opsForValue().increment(key);
        if (count == 1) redis.expire(key, Duration.ofMinutes(2));
        if (count > 30) {
          res.sendError(429);
          return;
        }
      } catch (org.springframework.dao.DataAccessException unavailable) {
        res.sendError(503);
        return;
      }
    }
    chain.doFilter(req, res);
  }
}
