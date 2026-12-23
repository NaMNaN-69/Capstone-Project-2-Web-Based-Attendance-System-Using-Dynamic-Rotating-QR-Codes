package cp.demo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class AttendanceMain {

    public static void main(String[] args) {
        SpringApplication.run(AttendanceMain.class, args);
    }
}
