CREATE TABLE stop (
    account TEXT NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    item TEXT NOT NULL,
    stop TEXT NOT NULL, -- As JSON
    PRIMARY KEY (account, item)
) STRICT;
