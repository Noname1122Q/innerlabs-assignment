package com.innerlabs.prompt_backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.retry.annotation.EnableRetry;

@SpringBootApplication
@EnableRetry
public class PromptBackendApplication {

	public static void main(String[] args) {
		SpringApplication.run(PromptBackendApplication.class, args);
	}

}
