package com.minden.repository;

import com.minden.entity.Worker;
import java.util.List;

public interface WorkerRepository {
    void saveAll(List<Worker> workers);
    List<Worker> fetchRange(long startId, long endId);
    long count();
    long getMaxId();
    void clearTable();
}
