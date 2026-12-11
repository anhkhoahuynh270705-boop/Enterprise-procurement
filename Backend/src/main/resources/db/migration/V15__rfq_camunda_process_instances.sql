ALTER TABLE rfqs
    ADD COLUMN IF NOT EXISTS initial_process_instance_id VARCHAR(100),
    ADD COLUMN IF NOT EXISTS result_process_instance_id VARCHAR(100);

CREATE INDEX IF NOT EXISTS idx_rfqs_initial_process_instance
    ON rfqs (initial_process_instance_id)
    WHERE initial_process_instance_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_rfqs_result_process_instance
    ON rfqs (result_process_instance_id)
    WHERE result_process_instance_id IS NOT NULL;
