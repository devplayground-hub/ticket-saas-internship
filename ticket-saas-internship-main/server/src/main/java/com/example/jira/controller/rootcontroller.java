package com.example.jira.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
@RestController
public class rootcontroller {
    @GetMapping("/")
    public String home(){
        return "Server is Running";
    }
    
}
