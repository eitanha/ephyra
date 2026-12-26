CREATE TABLE server (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL
) STRICT;

CREATE TABLE address (
    server TEXT NOT NULL REFERENCES server (id),
    address TEXT NOT NULL,
    UNIQUE (server, address)
) STRICT;

CREATE TABLE account (
    id TEXT PRIMARY KEY,
    server TEXT NOT NULL REFERENCES server (id),
    name TEXT NOT NULL
) STRICT;
