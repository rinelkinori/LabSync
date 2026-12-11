# LabSync

**A Java-Based Maintenance Reporting and Equipment Monitoring System for CIT Computer Laboratories Using Priority Queues and Hash Tables**

LabSync is a Java Swing desktop prototype for reporting and monitoring equipment problems in the computer laboratories of the College of Information Technology (CIT), University of Negros Occidental–Recoletos. Instructors submit equipment reports, and the admin/office role processes them in order of priority, marks them completed, and reviews the maintenance history of each workstation.

Every data structure and algorithm is custom-built. No `ArrayList`, `HashMap`, `LinkedList`, `Queue`, `Stack`, or `Collections.sort` is used to store or process records.

> **Prototype notice:** LabSync is a single-computer academic prototype tested with made-up data. See [Limitations](#limitations) before using it with real records.

## Features

- **Two roles:** CIT Instructor and Laboratory Admin/Office.
- **Report lifecycle:** Pending → In Progress → Completed, or Pending → Cancelled.
- **Priority-based processing:** the admin takes the next report from a priority queue (High before Medium before Low; ties go to the earlier Report ID).
- **Priority aging:** a Pending report rises one level for every 24 hours of waiting, up to High. Changing a priority restarts the clock.
- **Edit, cancel, delete:** instructors can edit or cancel their own Pending reports. Admins can edit or cancel any Pending report and delete any report.
- **Undo:** reverses the most recent admin status change (kept only while the program is running).
- **Equipment monitoring:** per-workstation maintenance history and an open-report counter.
- **Duplicate detection:** rejects a Pending report with the same Equipment ID and problem category.
- **Sorting:** report lists can be sorted by Report ID, Equipment ID, Priority, Status, or Date Reported.
- **User management:** registration, password change, and admin password reset.
- **Validation and access control:** role checks run in the program logic, not only by hiding pages.

## Data Structures and Algorithms

| Structure | Job in LabSync | Core cost |
|---|---|---|
| Dynamic array (`DynamicArray<T>`) | Stores equipment, reports, and accounts | Append O(1) amortized; removal O(n) |
| Hash tables ×4 (`HashTable<V>`) | Find equipment, reports, and accounts by key; detect duplicate Pending reports | O(1) average, O(n) worst case |
| Binary heap (`PriorityRepairQueue`) | Chooses the next Pending report | Insert, extract O(log n); peek O(1) |
| Singly linked list (`MaintenanceHistoryList`) | Per-equipment maintenance history | Append O(1); traverse O(n) |
| Stack (`LinkedStack<T>`) | Recent admin actions and Undo | Push, pop O(1) |
| Merge sort | Orders report lists by five criteria | O(n log n); best case O(n) |

The four hash tables use a polynomial string hash with separate chaining and resize when the load exceeds 0.75. Their keys are:

1. Equipment ID → Equipment
2. Report ID → Report
3. Username (lower-case) → Account
4. Equipment ID + problem category → Pending report (duplicate check)

## Architecture

LabSync has five layers, each with one job:

```
Presentation (Swing GUI)
        ↕
Application logic  (validation, role checks, edit / cancel / delete, undo, priority aging)
        ↕
Data model         (Account, Equipment, Report, ActionRecord)
        ↕
Data structures    (DynamicArray, HashTable ×4, PriorityRepairQueue,
                    MaintenanceHistoryList, LinkedStack, merge sort)
        ↕
Persistence        (reports.txt append-only log, users.txt)
```

## Requirements

- Java Development Kit (JDK) 8 or later with Swing. The paper's benchmarks used Java 25.
- Any OS that runs Java with a desktop environment (developed on Windows 11).

## Getting Started

The source file declares `package LabSyncGUI;`, so keep `LabSyncGUI.java` inside a folder named `LabSyncGUI` and compile from the parent folder.

```
project-root/
└── LabSyncGUI/
    └── LabSyncGUI.java
```

**Compile and run from the command line:**

```bash
cd project-root
javac LabSyncGUI/LabSyncGUI.java
java LabSyncGUI.LabSyncGUI
```

**Or in IntelliJ IDEA:** open the project, make sure the file sits in a `LabSyncGUI` package, and run the `main` method of `LabSyncGUI`.

On start-up, LabSync creates `reports.txt` and `users.txt` in the folder you run it from, and loads thirty demonstration workstations across three laboratories (IT Laboratory 1, 2, and 3).

## Demo Accounts (first run)

| Role | Username | Password |
|---|---|---|
| Instructor | `instructor` | `1234` |
| Admin/Office | `admin` | `1234` |

Passwords must be at least 4 characters. Anyone at the login screen can register a new instructor account.

## Usage

**Instructor:** Home, Submit Report, My Reports. Submit a report for a workstation, choose the problem category and priority (the description is limited to 300 characters), and track its status. Edit or cancel your own Pending reports.

**Admin/Office:** Home, Maintenance Reports, Equipment Status, User Management.
- Use **TAKE NEXT REPAIR** on the home screen to process the highest-priority report.
- Sort, search, edit, cancel, or delete reports in Maintenance Reports.
- View each workstation's maintenance history in Equipment Status.
- Create accounts and reset passwords in User Management.

## Data Files

| File | Contents |
|---|---|
| `reports.txt` | Append-only log. Each change writes one line, and a deleted report is marked `<id>\|DELETED`. The file is compacted when needed. |
| `users.txt` | One account per line: `username\|role\|password` |

## Testing and Results

The prototype was evaluated with correctness, integration, and regression tests and with timing benchmarks at 100 to 10,000 records.

| Test category | Total | Passed | Failed |
|---|---|---|---|
| Correctness | 44 | 44 | 0 |
| Integration | 8 | 8 | 0 |
| Regression | 8 | 8 | 0 |

At 10,000 records, 1,000 hash table lookups took 0.150 ms against 8.830 ms for a linear scan, and merge sort by Equipment ID took 6.060 ms (averages of five trials). These results apply only to the tested computer (Intel Core i5-12450H, 8 GB RAM, Windows 11) and the made-up test data.

## Limitations

- Single-computer prototype with no network or multi-user access.
- Data is stored in unencrypted local text files, and **passwords are stored as plain text**. Do not reuse real passwords.
- Test data is made up and covers only 30 workstations. The form allows at most 210 Pending reports (30 workstations × 7 problem categories).
- The reporter chooses the priority and the system does not verify it. The 24-hour aging period is fixed and was not tuned from data.
- Undo history is kept only while the program is running.
- Removing or updating a report in the heap is O(n) because the report must first be found. Applying aging can reach O(n²) when many reports are promoted together.
- No measurement of repair time or equipment availability was made.

## Future Work

1. Store passwords as salted slow hashes.
2. Add approval of new accounts and a lockout after failed logins.
3. Use a database with access control and multi-user access.
4. Store each report's position in the heap so removal and priority updates take O(log n).
5. Save the action history so Undo survives a restart, and study the aging period using real data.

## Authors

- Rhienelle R. Dulaca
- Yr Hagen B. Fernandez
- Brent John G. Tayo

College of Information Technology, University of Negros Occidental–Recoletos, Bacolod City, Philippines.

Instructor: Mr. Maxil S. Urocay, MSCS candidate (Data Structures and Algorithms).

## Documentation

The full paper is in this repository: [K22_LABSYNC_IMRAD.pdf](K22_LABSYNC_IMRAD.pdf).

## License

No license has been specified. Add one (for example, MIT) before sharing the code for reuse.
