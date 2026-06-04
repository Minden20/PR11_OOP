package com.minden.entity;

import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Worker {
    private Long id;
    private String firstName;
    private String lastName;
    private String gender;
    private String education;
    private double salary;
    private LocalDate birthDate;
    private LocalDate hireDate;
    private int hoursWorked;
    private LocalDate workDate;
}
