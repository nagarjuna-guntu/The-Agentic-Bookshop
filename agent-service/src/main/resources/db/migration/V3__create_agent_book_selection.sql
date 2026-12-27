CREATE TABLE agent_book_selection (
    selection_id UUID PRIMARY KEY,
    session_id VARCHAR(36) NOT NULL,
    isbn VARCHAR(13) NOT NULL,
    title TEXT NOT NULL,
    author TEXT NOT NULL,
    price DOUBLE PRECISION,
    publisher TEXT NOT NULL,
    position SMALLINT NOT NULL CHECK (position BETWEEN 0 AND 4),
    CONSTRAINT uq_agent_book_selection_session_position
        UNIQUE (session_id, position)
);

CREATE INDEX ix_agent_book_selection_session
    ON agent_book_selection (session_id, position);