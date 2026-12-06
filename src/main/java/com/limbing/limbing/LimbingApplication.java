package com.limbing.limbing;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.modulith.Modulithic;

@Modulithic(sharedModules = {"common"})
@SpringBootApplication
public class LimbingApplication {

	public static void main(String[] args) {
		SpringApplication.run(LimbingApplication.class, args);
	}

}
