package com.minden;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.DoubleSummaryStatistics;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import com.minden.entity.ConnectionPool;
import com.minden.entity.Worker;
import com.minden.generator.DataGenerator;
import com.minden.repository.WorkerRepository;
import com.minden.repository.WorkerRepositoryImpl;

public class BenchmarkApp {

    private static final int TOTAL_RECORDS = 1_000_000;
    private static final LocalDate START_PERIOD = LocalDate.of(2026, 5, 1);
    private static final LocalDate END_PERIOD = LocalDate.of(2026, 5, 15);
    private static final int EXP_LIMIT_YEARS = 4;

    public static void main(String[] args) {

        int threads = Runtime.getRuntime().availableProcessors();
        System.out.println("Доступні потоки процесора: " + threads);

        ConnectionPool connectionPool = null;
        try {
            connectionPool = new ConnectionPool(threads + 2);
            WorkerRepository repository = new WorkerRepositoryImpl(connectionPool);

            long currentCount = repository.count();
            if (currentCount < TOTAL_RECORDS) {
                DataGenerator generator = new DataGenerator(repository);
                generator.generateAndSave(TOTAL_RECORDS, threads);
            } else {
                System.out.printf("База даних вже містить %d записів. Пропуск генерації.%n", currentCount);
            }

            long maxId = repository.getMaxId();
            System.out.println("Максимальний ID робітника в базі даних: " + maxId);

            System.out.println("Завантаження 1 000 000 записів у пам'ять для Stream-тестів");
            long startLoad = System.currentTimeMillis();
            List<Worker> allWorkers = repository.fetchRange(1, maxId);
            System.out.printf("Всі записи завантажено за %.2f секунд.%n", (System.currentTimeMillis() - startLoad) / 1000.0);

            System.out.println("Загрузка JVM");
            for (int i = 0; i < 3; i++) {
                runSingleThreaded(allWorkers);
                runParallelStream(allWorkers);
                runCustomMultiThreaded(repository, maxId, threads);
            }
            System.out.println("Загрузка завершено. Запуск бенчмарків...");

            long t1 = System.nanoTime();
            Results r1 = runSingleThreaded(allWorkers);
            long singleThreadTimeMs = (System.nanoTime() - t1) / 1_000_000;

            long t2 = System.nanoTime();
            Results r2 = runParallelStream(allWorkers);
            long parallelStreamTimeMs = (System.nanoTime() - t2) / 1_000_000;

            long t3 = System.nanoTime();
            Results r3 = runCustomMultiThreaded(repository, maxId, threads);
            long customMultiThreadTimeMs = (System.nanoTime() - t3) / 1_000_000;

            printReport(threads, singleThreadTimeMs, parallelStreamTimeMs, customMultiThreadTimeMs, r1, r2, r3);

        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            if (connectionPool != null) {
                try {
                    try (java.sql.Connection conn = connectionPool.getConnection(); java.sql.Statement stmt = conn.createStatement()) {
                        stmt.execute("SHUTDOWN");
                    } catch (Exception e) {
                        System.err.println("Помилка при закритті з'єднання: " + e.getMessage());
                    }
                } finally {
                    connectionPool.shutdown();
                }
            }
        }
    }

    private static Results runSingleThreaded(List<Worker> workers) {
        double avgSalarySum = 0;
        int avgSalaryCount = 0;
        int expCount = 0;
        double maxSalary = Double.MIN_VALUE;
        double minSalary = Double.MAX_VALUE;
        int masterEdCount = 0;
        int maleCount = 0;
        int femaleCount = 0;
        long totalHours = 0;
        double ageGroupSum = 0;
        int ageGroupCount = 0;

        LocalDate now = LocalDate.now();

        for (Worker w : workers) {
            if (!w.getWorkDate().isBefore(START_PERIOD) && !w.getWorkDate().isAfter(END_PERIOD)) {
                avgSalarySum += w.getSalary();
                avgSalaryCount++;
            }

            long expYears = ChronoUnit.YEARS.between(w.getHireDate(), now);
            if (expYears > EXP_LIMIT_YEARS) {
                expCount++;
            }

            if (w.getSalary() > maxSalary) {
                maxSalary = w.getSalary();
            }
            if (w.getSalary() < minSalary) {
                minSalary = w.getSalary();
            }

            if ("MASTER".equals(w.getEducation())) {
                masterEdCount++;
            }

            if ("MALE".equals(w.getGender())) {
                maleCount++;
            } else if ("FEMALE".equals(w.getGender())) {
                femaleCount++;
            }

            if (!w.getWorkDate().isBefore(START_PERIOD) && !w.getWorkDate().isAfter(END_PERIOD)) {
                totalHours += w.getHoursWorked();
                int age = (int) ChronoUnit.YEARS.between(w.getBirthDate(), now);
                int group = getAgeGroupId(age);
                ageGroupSum += group;
                ageGroupCount++;
            }
        }

        Results res = new Results();
        res.avgSalary = avgSalaryCount > 0 ? (avgSalarySum / avgSalaryCount) : 0;
        res.expCount = expCount;
        res.maxSalary = maxSalary;
        res.minSalary = minSalary;
        res.masterCount = masterEdCount;
        res.maleCount = maleCount;
        res.femaleCount = femaleCount;
        res.totalHours = totalHours;
        res.avgAgeGroup = ageGroupCount > 0 ? (ageGroupSum / ageGroupCount) : 0;

        res.sumSalary = avgSalarySum;
        res.cntSalary = avgSalaryCount;
        res.sumAgeGroup = ageGroupSum;
        res.cntAgeGroup = ageGroupCount;
        return res;
    }

    private static Results runParallelStream(List<Worker> workers) {
        LocalDate now = LocalDate.now();

        OptionalDouble avgSalary = workers.parallelStream()
                .filter(w -> !w.getWorkDate().isBefore(START_PERIOD) && !w.getWorkDate().isAfter(END_PERIOD))
                .mapToDouble(Worker::getSalary)
                .average();

        long expCount = workers.parallelStream()
                .filter(w -> ChronoUnit.YEARS.between(w.getHireDate(), now) > EXP_LIMIT_YEARS)
                .count();

        DoubleSummaryStatistics stats = workers.parallelStream()
                .mapToDouble(Worker::getSalary)
                .summaryStatistics();

        long masterCount = workers.parallelStream()
                .filter(w -> "MASTER".equals(w.getEducation()))
                .count();

        Map<String, Long> genderMap = workers.parallelStream()
                .collect(Collectors.groupingBy(Worker::getGender, Collectors.counting()));

        long totalHours = workers.parallelStream()
                .filter(w -> !w.getWorkDate().isBefore(START_PERIOD) && !w.getWorkDate().isAfter(END_PERIOD))
                .mapToLong(Worker::getHoursWorked)
                .sum();

        OptionalDouble avgAgeGroup = workers.parallelStream()
                .filter(w -> !w.getWorkDate().isBefore(START_PERIOD) && !w.getWorkDate().isAfter(END_PERIOD))
                .mapToDouble(w -> {
                    int age = (int) ChronoUnit.YEARS.between(w.getBirthDate(), now);
                    return getAgeGroupId(age);
                })
                .average();

        Results res = new Results();
        res.avgSalary = avgSalary.orElse(0);
        res.expCount = (int) expCount;
        res.maxSalary = stats.getMax();
        res.minSalary = stats.getMin();
        res.masterCount = (int) masterCount;
        res.maleCount = genderMap.getOrDefault("MALE", 0L).intValue();
        res.femaleCount = genderMap.getOrDefault("FEMALE", 0L).intValue();
        res.totalHours = totalHours;
        res.avgAgeGroup = avgAgeGroup.orElse(0);
        return res;
    }

    private static Results runCustomMultiThreaded(WorkerRepository repository, long maxId, int threadCount) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        List<Future<Results>> futures = new ArrayList<>(threadCount);

        long chunkSize = maxId / threadCount;
        for (int i = 0; i < threadCount; i++) {
            long startId = i * chunkSize + 1;
            long endId = (i == threadCount - 1) ? maxId : (startId + chunkSize - 1);

            futures.add(executor.submit(() -> {
                List<Worker> chunk = repository.fetchRange(startId, endId);
                return runSingleThreaded(chunk);
            }));
        }

        executor.shutdown();
        executor.awaitTermination(2, TimeUnit.MINUTES);

        int expCount = 0;
        double maxSalary = Double.MIN_VALUE;
        double minSalary = Double.MAX_VALUE;
        int masterCount = 0;
        int maleCount = 0;
        int femaleCount = 0;
        long totalHours = 0;

        double salSum = 0;
        int salCnt = 0;
        double ageSum = 0;
        int ageCnt = 0;

        for (Future<Results> f : futures) {
            Results r = f.get();
            expCount += r.expCount;
            if (r.maxSalary > maxSalary) maxSalary = r.maxSalary;
            if (r.minSalary < minSalary) minSalary = r.minSalary;
            masterCount += r.masterCount;
            maleCount += r.maleCount;
            femaleCount += r.femaleCount;
            totalHours += r.totalHours;

            salSum += r.sumSalary;
            salCnt += r.cntSalary;
            ageSum += r.sumAgeGroup;
            ageCnt += r.cntAgeGroup;
        }

        Results merged = new Results();
        merged.expCount = expCount;
        merged.maxSalary = maxSalary;
        merged.minSalary = minSalary;
        merged.masterCount = masterCount;
        merged.maleCount = maleCount;
        merged.femaleCount = femaleCount;
        merged.totalHours = totalHours;
        merged.avgSalary = salCnt > 0 ? (salSum / salCnt) : 0;
        merged.avgAgeGroup = ageCnt > 0 ? (ageSum / ageCnt) : 0;

        return merged;
    }

    private static int getAgeGroupId(int age) {
        if (age <= 25) {
            return 1;
        }
        if (age <= 45) {
            return 2;
        }
        return 3;
    }

    private static class Results {

        double avgSalary;
        int expCount;
        double maxSalary;
        double minSalary;
        int masterCount;
        int maleCount;
        int femaleCount;
        long totalHours;
        double avgAgeGroup;
        double sumSalary;
        int cntSalary;
        double sumAgeGroup;
        int cntAgeGroup;
    }

    private static void printReport(int threads, long tSingle, long tParStream, long tCustom,
            Results r1, Results r2, Results r3) {
        System.out.println("\n=================================================");
        System.out.println("              ЗВІТ БЕНЧМАРКУ (1 млн записів)     ");
        System.out.println("=================================================");
        System.out.printf("| Метрика / Метод             | Однопотоковий   | parallelStream() | Кастомний багатопотоковий (%d потоків) |\n", threads);
        System.out.println("|-----------------------------|-----------------|------------------|----------------------------------------|");
        System.out.printf("| Час виконання               | %10d мс    | %11d мс    | %32d мс    |\n", tSingle, tParStream, tCustom);
        System.out.printf("| 3.1. Середня ЗП за період   | %12.2f    | %13.2f    | %34.2f    |\n", r1.avgSalary, r2.avgSalary, r3.avgSalary);
        System.out.printf("| 3.2. К-сть досвід > 4 років | %12d    | %13d    | %34d    |\n", r1.expCount, r2.expCount, r3.expCount);
        System.out.printf("| 3.3. Мінімальна ЗП          | %12.2f    | %13.2f    | %34.2f    |\n", r1.minSalary, r2.minSalary, r3.minSalary);
        System.out.printf("| 3.3. Максимальна ЗП         | %12.2f    | %13.2f    | %34.2f    |\n", r1.maxSalary, r2.maxSalary, r3.maxSalary);
        System.out.printf("| 3.4. К-сть з вищою освітою  | %12d    | %13d    | %34d    |\n", r1.masterCount, r2.masterCount, r3.masterCount);
        System.out.printf("| 3.5. Кількість чоловіків    | %12d    | %13d    | %34d    |\n", r1.maleCount, r2.maleCount, r3.maleCount);
        System.out.printf("| 3.5. Кількість жінок        | %12d    | %13d    | %34d    |\n", r1.femaleCount, r2.femaleCount, r3.femaleCount);
        System.out.printf("| 3.6. Загальна к-сть годин   | %12d    | %13d    | %34d    |\n", r1.totalHours, r2.totalHours, r3.totalHours);
        System.out.printf("| 3.7. Сер. вікова група      | %12.2f    | %13.2f    | %34.2f    |\n", r1.avgAgeGroup, r2.avgAgeGroup, r3.avgAgeGroup);
        System.out.println("=================================================");

        System.out.println("\nПідсумок аналізу продуктивності:");
        System.out.println("1. Однопотоковий: Працює виключно в оперативній пам'яті послідовно.");
        System.out.println("2. parallelStream(): Використовує загальний ForkJoinPool для паралельної обробки колекції в оперативній пам'яті.");
        System.out.println("3. Кастомний багатопотоковий: Розділяє запити до БД на діапазони, паралельно витягуючи дані з бази та проводячи обчислення.");

    }
}
