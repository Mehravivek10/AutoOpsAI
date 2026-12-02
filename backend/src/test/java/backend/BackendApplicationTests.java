package backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(classes=com.autoops.BackendApplication.class, properties={
	"spring.flyway.enabled=false",
	"spring.jpa.hibernate.ddl-auto=create-drop",
	"spring.datasource.url=jdbc:h2:mem:autoops;MODE=PostgreSQL",
	"spring.datasource.driver-class-name=org.h2.Driver"
})
class BackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
