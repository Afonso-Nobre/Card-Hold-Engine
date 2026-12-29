# Card hold engine

A small Java and PostgreSQL backend that takes a card payment from hold to final charge, and keeps the balance right when messages arrive twice, at the same time or without their hold.

## Scenario

When a hotel puts a hold on your card, the money is still yours, but you can't spend it. The final charge comes later and may be a different amount. If the two are handled badly, a customer can pay twice or spend money that is already promised. I wanted to understand what it takes to get this right, especially when two requests touch the same account at the same moment.

## How it works

Each account has two balances:

- **Total:** the money in the account.
- **Available:** the total minus everything on hold.

### Rules

| Payment is | Hold arrives | Charge arrives | Cancel arrives |
|---|---|---|---|
| **New** | Accepted if enough is available | Accepted | Declined |
| **On hold** | Declined | Accepted | Accepted, money released |
| **Completed** | Accepted, nothing changes | Declined | Declined |
| **Cancelled** | Declined | Declined | Accepted, nothing changes |

- **Hold:** lowers the available balance only.
- **Charge:** replaces the hold, even if the amount is different. It goes through even when money is short, because the merchant is owed it, so the balance can go negative.
- **Cancel:** gives the held money back.
- **Repeats:** every message has an ID. A repeat gets the original answer and changes nothing.

Example, starting from €250:

| Step | Available | Total |
|---|---|---|
| Hold €200 | €50 | €250 |
| Charge €230 | €20 | €20 |

## Decisions

### Letting the database protect the rules

The tables changed more than any other part of the project. My first draft stored amounts as `money`, let one message ID be used on two paymentsService, and could not save a declined hold. Now amounts are whole cents, message IDs are unique within an account, and available can never be higher than total. If the Java code gets one of these wrong, the database refuses the change.

### Testing the balances, not only the answers

My first test for `hold` passed while the code was wrong: it returned the right answers but lowered the total as well as the available balance. Since then, the tests check what is stored after each call. The rules table above gave me most of the test cases.

### Locking the account row

Two holds of €200 on a €250 account could both be accepted if they arrived together, because both read the balance before either changed it. I reproduced this with a failing test, then made every operation lock the account row (`SELECT ... FOR UPDATE`) before reading anything else.

The cost is that paymentsService on one account wait for each other. Payments on different accountsRepository still run in parallel. Each transaction locks only one account, so two of them cannot deadlock.

## Run it

You need Java 21 and Docker. On Windows, use `.\gradlew` and `curl.exe`.

```
docker compose up -d
./gradlew run
```

In a second terminal, open an account with €250, hold €200, charge €230 and look at the result:

```
curl -d "accountId=1&amountCents=25000" localhost:8080/accountsRepository
curl -d "messageId=1&paymentId=7&accountId=1&amountCents=20000" localhost:8080/holds
curl -d "messageId=2&paymentId=7&accountId=1&amountCents=23000" localhost:8080/charges
curl localhost:8080/accountsRepository/1
```

The last command should print `available=2000 total=2000`. To cancel a hold, send `messageId`, `paymentId` and `accountId` to `/cancels`.

## Tests

```
./gradlew test
```

The tests run against a real PostgreSQL in a container. They cover each operation, two holds arriving at the same moment, and the same message arriving twice at once.

A simulator also sends about 2,400 random messages from 8 threads, then checks that:

1. Total equals the starting balance minus all completed paymentsService.
2. Available equals total minus all active holds.
3. A repeated message always got the same answer.

## Scope and next steps

The project covers holds, charges and cancels in one currency. It is a learning project, so it has no login or other security.

Next, I would add:

- **Expiry:** release a hold after a time limit, but still accept a late charge, because the merchant may still be owed the money.
- **Early cancels:** remember a cancel that arrives before its hold. Today it is declined, and the hold is then accepted.
- **Stricter message checks:** reject a known message ID that comes with different details, and give unknown accountsRepository their own error.
- **Refunds:** return money after a completed charge.
- **Transfers between accountsRepository:** each one would lock two accountsRepository, so A to B and B to A could deadlock. Always locking the lower account ID first prevents this.

## How I used AI

I defined the payment rules, designed the tables, and wrote the hold, charge and cancel logic.

I used Claude to write the project setup, the HTTP layer, the simulator, some of the tests and the first draft of this README.