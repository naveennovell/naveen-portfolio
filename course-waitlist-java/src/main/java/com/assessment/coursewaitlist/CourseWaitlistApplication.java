package com.assessment.coursewaitlist;

import com.assessment.coursewaitlist.config.CourseOfferingProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(CourseOfferingProperties.class)
public class CourseWaitlistApplication {

    public static void main(String[] args) {
        SpringApplication.run(CourseWaitlistApplication.class, args);
    }
}
