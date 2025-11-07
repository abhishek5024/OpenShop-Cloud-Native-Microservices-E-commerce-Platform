//package com.openshop.userservice.config;
//
//import com.openshop.userservice.model.Role;
//import com.openshop.userservice.model.User;
//import com.openshop.userservice.service.UserService;
//import org.springframework.boot.CommandLineRunner;
//import org.springframework.context.annotation.Bean;
//import org.springframework.security.crypto.password.PasswordEncoder;
//import org.springframework.stereotype.Component;
//
//@Component
//public class DataInitializer {
//
//    private final UserService userService;
//    private final PasswordEncoder passwordEncoder;
//
//    public DataInitializer(UserService userService, PasswordEncoder passwordEncoder) {
//        this.userService = userService;
//        this.passwordEncoder = passwordEncoder;
//    }
//
//    @Bean
//    public CommandLineRunner initData(UserService userService) {
//        return args -> {
//            // Create Users
//            createUserIfNotExists(
//                    "admin",
//                    "Michael Scott",
//                    "michael@dundermifflin.com",
//                    "pwd",
//                    Role.ADMIN,
//                    userService
//            );
//        };
//
//    }
//    private User createUserIfNotExists (String username, String name, String email, String password, Role
//            role, UserService userService){
//        if (userService.findByUsername(username).isEmpty()) {
//            User user = User.builder()
//                    .username(username)
//                    .name(name)
//                    .email(email)
//                    .password(password)
//                    .role(role)
//                    .isActive(true)
//                    .build();
//
//            System.out.println(role.name() + " user created: " + username);
//            return userService.createUser(user);
//        } else {
//            System.out.println(role.name() + " user already exists: " + username);
//            return null;
//        }
//    }
//}