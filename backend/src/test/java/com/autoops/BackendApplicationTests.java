package com.autoops;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// Never inherit DB_URL, Flyway or monitoring workers from a developer's environment.
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:context-only;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "app.engine.workers=0",
        "app.catalog.enabled=false"
})
class BackendApplicationTests {

	@Test
	void contextLoads() {
	}

}

