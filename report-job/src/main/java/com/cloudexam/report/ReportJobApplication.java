package com.cloudexam.report;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class ReportJobApplication {
    public static void main(String[] args) {
        System.exit(SpringApplication.exit(SpringApplication.run(ReportJobApplication.class, args)));
    }
}
