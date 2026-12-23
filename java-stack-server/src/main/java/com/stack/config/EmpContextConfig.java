package com.stack.config;

import com.stack.common.EmpContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 从 X-Emp-No 请求头读取当前操作员工号。
 */
@Configuration
public class EmpContextConfig implements WebMvcConfigurer {

    private static final String EMP_NO_REGEX = "^\\d{7}$";

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new EmpContextInterceptor())
                .addPathPatterns("/api/**");
    }

    private static class EmpContextInterceptor implements HandlerInterceptor {

        @Override
        public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
            String empNo = request.getHeader("X-Emp-No");
            if (empNo != null && empNo.trim().matches(EMP_NO_REGEX)) {
                EmpContext.setEmpNo(empNo.trim());
            } else {
                EmpContext.setEmpNo(EmpContext.DEFAULT_EMP_NO);
            }
            return true;
        }

        @Override
        public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                    Object handler, Exception exception) {
            EmpContext.clear();
        }
    }
}
