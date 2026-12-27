CREATE TABLE accounts (
    accountID integer PRIMARY KEY,
    totalCents bigint NOT NULL,
    availableCents bigint NOT NULL,
    CONSTRAINT total_no_smaller_than_available CHECK (totalCents >= availableCents)
);

CREATE TYPE PaymentState AS ENUM ('Hold', 'Expired', 'Cancelled', 'Completed', 'EarlyCancel');

CREATE TABLE payments (
    accountID integer REFERENCES accounts (accountID) ON DELETE RESTRICT,
    paymentID integer,
    state PaymentState NOT NULL,
    createdAt timestamptz NOT NULL,
    paymentCents bigint NOT NULL,
    PRIMARY KEY (accountID, paymentID),
    CONSTRAINT payment_not_negative CHECK (paymentCents >= 0)
);

CREATE TYPE MessageType AS ENUM ('Hold', 'Charge', 'Cancel');

CREATE TABLE messages (
    accountID integer,
    paymentID integer NOT NULL,
    messageID integer,
    type MessageType NOT NULL,
    createdAt timestamptz NOT NULL,
    messageCents bigint NOT NULL,
    answer boolean NOT NULL,
    FOREIGN KEY (accountID) REFERENCES accounts (accountID) ON DELETE RESTRICT,
    PRIMARY KEY (accountID, messageID),
    CONSTRAINT message_not_negative CHECK (messageCents >= 0)
);
