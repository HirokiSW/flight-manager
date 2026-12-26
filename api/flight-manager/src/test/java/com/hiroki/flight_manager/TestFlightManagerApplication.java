package com.hiroki.flight_manager;

import org.springframework.boot.SpringApplication;

public class TestFlightManagerApplication {

	public static void main(String[] args) {
		SpringApplication.from(FlightManagerApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
