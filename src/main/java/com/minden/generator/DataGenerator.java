package com.minden.generator;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.github.javafaker.Faker;
import com.minden.entity.Worker;
import com.minden.repository.WorkerRepository;

public class DataGenerator {

    private final WorkerRepository repository;

    public DataGenerator(WorkerRepository repository) {
        this.repository = repository;
    }

    public void generateAndSave(int totalRecords, int threadCount) throws InterruptedException {
        System.out.printf("Початок генерації %d робітників з використанням %d потоків...%n", totalRecords, threadCount);
        long start = System.currentTimeMillis();

        repository.clearTable();

        int batchSize = 10000;
        final int totalBatches = (totalRecords % batchSize == 0) ? (totalRecords / batchSize) : (totalRecords / batchSize + 1);

        ExecutorService executor = Executors.newFixedThreadPool(threadCount);

        final int finalBatchSize = batchSize;

        for (int i = 0; i < totalBatches; i++) {
            final int batchIndex = i;
            executor.submit(() -> {
                Faker faker = new Faker();
                Random random = new Random();
                String[] genders = {"MALE", "FEMALE"};
                String[] educations = {"HIGHER", "SECONDARY", "BACHELOR", "MASTER"};

                int size = (batchIndex == totalBatches - 1) ? (totalRecords - batchIndex * finalBatchSize) : finalBatchSize;

                if (size <= 0) {
                    return;
                }

                List<Worker> list = new ArrayList<>(size);
                for (int j = 0; j < size; j++) {
                    String gender = genders[random.nextInt(genders.length)];
                    String firstName = faker.name().firstName();
                    String lastName = faker.name().lastName();
                    String education = educations[random.nextInt(educations.length)];
                    double salary = 800.0 + (faker.number().randomDouble(2, 0, 9200));

                    LocalDate birthDate = faker.date().birthday(18, 65).toInstant()
                            .atZone(ZoneId.systemDefault()).toLocalDate();

                    LocalDate hireDate = LocalDate.now().minusYears(random.nextInt(20)).minusDays(random.nextInt(365));

                    int hoursWorked = random.nextInt(200);
                    LocalDate workDate = LocalDate.of(2026, 5, 1).plusDays(random.nextInt(60));

                    list.add(Worker.builder()
                            .firstName(firstName)
                            .lastName(lastName)
                            .gender(gender)
                            .education(education)
                            .salary(salary)
                            .birthDate(birthDate)
                            .hireDate(hireDate)
                            .hoursWorked(hoursWorked)
                            .workDate(workDate)
                            .build());
                }
                repository.saveAll(list);
            });
        }

        executor.shutdown();
        executor.awaitTermination(10, TimeUnit.MINUTES);

        long duration = System.currentTimeMillis() - start;
        System.out.printf("Генерацію бази даних завершено. Додано %d записів за %.2f секунд.%n",
                repository.count(), duration / 1000.0);
    }
}
