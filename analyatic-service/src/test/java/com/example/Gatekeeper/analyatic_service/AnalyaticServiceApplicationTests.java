package com.example.Gatekeeper.analyatic_service;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
		"jwt.secret=" + TestTokens.SECRET,
		"spring.kafka.listener.auto-startup=false",
		"spring.mongodb.uri=${GATEKEEPER_MONGODB_TEST_URI:mongodb://localhost:27017/gatekeeper_analytics_test}" })
class AnalyaticServiceApplicationTests {

	@Test
	void contextLoads() {
	}

}
