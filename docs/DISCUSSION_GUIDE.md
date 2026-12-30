# Discussion guide

Course: Java Programming | Dr. Mohammed AbdelFattah

1. **Why SQLite?** The database is a local file. JDBC gives Java a SQL interface;
   no database service is required on the examiner's machine.
2. **Why a separate sale_items table?** One invoice contains many products.
   A line stores quantity and a snapshot of the sale price/name.
3. **Where is OOP?** Models are immutable records, the service encapsulates rules,
   Database encapsulates connections/schema, Passwords encapsulates hashing, and
   the JFrame owns presentation. Role is an enum; objects compose these parts.
4. **Why cents?** Integer piastres give exact arithmetic. Binary floating point
   would make values like 0.1 inexact. BigDecimal parses decimal user input.
5. **What is a transaction?** Reserve all stock, insert header/lines and ledger,
   commit together. Any error rolls the connection back.
6. **How do you stop overselling?** An atomic guarded UPDATE only succeeds when
   active stock is at least the requested quantity. Java checks affected rows.
7. **Why keep historical prices?** Product prices change. Reports and refunds
   must use the price stored in the original sale line.
8. **How do partial returns work?** Returnable = sold - previous returned units.
   Returns reference sale_items and restore stock in the same transaction.
   A database trigger also rejects excess cumulative returns.
9. **How are permissions enforced?** StoreService checks the logged-in role for
   every business operation; hiding a Swing button alone would be insufficient.
10. **Is revenue profit?** No. Daily net = gross sales - refunds; no cost/tax model.
11. **What is tested?** See TEST_REPORT.md and the reproducible source tests.
12. **What would you improve later?** Receipt pagination/layout, approved damaged
    returns, more UI accessibility/scaling checks, account deactivation, database
    migrations and backup automation. These are future additions, not claims.

Explain the path: button listener -> StoreService -> prepared JDBC statement ->
SQLite transaction -> updated table/report. Demonstrate one deliberately failed
sale and show that inventory did not change.
