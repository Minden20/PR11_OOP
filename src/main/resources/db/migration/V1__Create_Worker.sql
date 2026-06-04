CREATE TABLE worker (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    gender VARCHAR(10) NOT NULL,
    education VARCHAR(50) NOT NULL,
    salary DOUBLE NOT NULL,
    birth_date DATE NOT NULL,
    hire_date DATE NOT NULL,
    hours_worked INT NOT NULL,
    work_date DATE NOT NULL
);

-- Add index on ID and work_date for query optimizations
CREATE INDEX idx_worker_work_date ON worker(work_date);
CREATE INDEX idx_worker_hire_date ON worker(hire_date);
