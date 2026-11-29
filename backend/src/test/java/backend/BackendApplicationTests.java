package backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(classes=com.autoops.BackendApplication.class, properties={"spring.flyway.enabled=false","spring.jpa.hibernate.ddl-auto=none","spring.datasource.url=jdbc:postgresql://127.0.0.1:1/unused"})
class BackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
