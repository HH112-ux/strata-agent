CREATE TABLE workflow_checkpoint (
    instance_id VARCHAR(128) NOT NULL,
    sequence BIGINT NOT NULL CHECK (sequence >= 0),
    trace_id VARCHAR(128) NOT NULL,
    status VARCHAR(32) NOT NULL,
    next_node_id VARCHAR(128),
    definition_json JSONB NOT NULL,
    state_json JSONB NOT NULL,
    executed_nodes_json JSONB NOT NULL,
    events_json JSONB NOT NULL,
    corrections_json JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT workflow_checkpoint_next_node_id_format
        CHECK (next_node_id IS NULL OR next_node_id ~ '^[A-Za-z_][A-Za-z0-9_-]{0,127}$'),
    PRIMARY KEY (instance_id, sequence)
);

CREATE INDEX workflow_checkpoint_instance_sequence_idx
    ON workflow_checkpoint (instance_id, sequence DESC);
