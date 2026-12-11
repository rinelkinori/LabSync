package LabSyncGUI;// LabSyncGUI.java
// LabSync: A Java-Based Maintenance Reporting and Equipment Monitoring System
//          for CIT Computer Laboratories Using Priority Queues and Hash Tables
//
// FINAL TERM VERSION - every data structure and algorithm below is custom-built:
//   1. DynamicArray<T>           resizable array (record storage, merge sort)
//   2. MaintenanceHistoryList    singly linked list (per-equipment history)
//   3. PriorityRepairQueue       priority queue as a BINARY HEAP stored in an array
//   4. LinkedStack<T>            stack (recent admin actions + undo)
//   5. HashTable<V>              hash table with separate chaining; four instances:
//                                  Equipment ID -> Equipment
//                                  Report ID    -> Report
//                                  Equipment ID + problem -> Pending Report (duplicate check)
//                                  Username     -> Account
//   6. Merge sort                DynamicArray.sort(Comparator)  (replaces the prelim insertion sort)
//
// What the final term adds to the midterm prototype (Chapter 6, Table 45):
//   1. Edit, cancel and delete reports (heap remove / re-prioritize, history list remove)
//   2. User registration and management (accounts + roles, passwords stored as plain text, users.txt)
//   3. Save only the changed report (append-only log with compaction, not a full rewrite)
//   4. Merge sort, O(n log n), instead of insertion sort, O(n^2)
//   5. Equipment history is no longer copied at every submission (open-report counter per PC)
//   6. Priority aging (a Pending report is promoted one level per waiting period) and priority
//      change after submission (both re-order the heap)
// No java.util.ArrayList, HashMap, LinkedList, Queue, Stack or Collections.sort
// is used to store or process records. (Comparator and Iterator are plain
// interfaces, not collections.)

import javax.swing.*;
import javax.swing.table.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.*;
import java.io.*;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Comparator;
import java.util.Date;
import java.util.EmptyStackException;
import java.util.Iterator;
import java.util.NoSuchElementException;

public class LabSyncGUI {

    // ---------- UI constants ----------
    static final Color BLUE = new Color(41, 128, 205);
    static final Color DARK_BLUE = new Color(25, 85, 150);
    static final Color ORANGE = new Color(240, 130, 40);
    static final Color AMBER = new Color(240, 173, 40);
    static final Color GREEN = new Color(92, 184, 92);
    static final Color RED = new Color(214, 69, 65);
    static final Color DARK_RED = new Color(160, 35, 32);
    static final Color GRAY = new Color(130, 136, 144);
    static final Color SIDEBAR_BG = new Color(243, 244, 246);
    static final Color PAGE_BG = new Color(246, 248, 250);
    static final Color HEADER_BG = new Color(238, 241, 245);
    static final Color ROW_ALT = new Color(238, 240, 244);
    static final Color GRID = new Color(223, 227, 232);
    static final Color BORDER_C = new Color(205, 211, 218);
    static final Color TEXT = new Color(55, 60, 66);
    static final Color MUTED = new Color(120, 126, 134);
    static final Color WHITE = Color.WHITE;
    static final String FONT = "SansSerif";
    static final String DETAIL_HINT = "Select a report from the table to view its details.";

    // Not final so the tests can point them at temporary files.
    static String reportFile = "reports.txt";
    static String userFile = "users.txt";

    // Report statuses (lifecycle: Pending -> In Progress -> Completed; Pending -> Cancelled)
    static final String PENDING = "Pending";
    static final String IN_PROGRESS = "In Progress";
    static final String COMPLETED = "Completed";
    static final String CANCELLED = "Cancelled";
    static final String[] STATUSES = {PENDING, IN_PROGRESS, COMPLETED, CANCELLED};

    static final String ROLE_INSTRUCTOR = "Instructor";
    static final String ROLE_ADMIN = "Admin";

    static final String[] LABS = {"IT Laboratory 1", "IT Laboratory 2", "IT Laboratory 3"};
    static final String[] PROBLEMS = {"Won't Turn On", "No Display", "Keyboard Not Working",
            "Mouse Not Working", "Slow Computer", "Internet Problem", "Other"};

    static final int MAX_DESCRIPTION = 300;
    static final String DELETED = "DELETED";            // marker line in reports.txt: "<id>|DELETED"

    static JFrame frame;
    static String currentUser;                          // username of the logged-in account
    static String currentRole;                          // ROLE_INSTRUCTOR or ROLE_ADMIN

    // =====================================================================
    // DATA STRUCTURE 1: Resizable array (generic)
    // Starts with capacity 4 and doubles when full.
    //   get(i)       O(1)
    //   add(x)       O(1) amortized, O(n) on the occasional resize
    //   removeAt(i)  O(n)  (elements after i shift left)
    //   sort(cmp)    O(n log n) merge sort, stable, O(n) extra space
    //   insertionSort(cmp)  O(n^2) worst case; kept only so the two sorts can be compared
    // Space: O(n); capacity can be up to 2x size right after a resize.
    // =====================================================================
    static class DynamicArray<T> implements Iterable<T> {
        private Object[] data = new Object[4];
        private int size = 0;

        void add(T item) {
            if (size == data.length) resize();
            data[size++] = item;
        }

        @SuppressWarnings("unchecked")
        T get(int index) {
            if (index < 0 || index >= size) throw new IndexOutOfBoundsException("Index: " + index);
            return (T) data[index];
        }

        void removeAt(int index) {
            if (index < 0 || index >= size) throw new IndexOutOfBoundsException("Index: " + index);
            for (int i = index; i < size - 1; i++) data[i] = data[i + 1];
            data[--size] = null;
        }

        // Position of this exact object (same reference), or -1. O(n).
        int indexOfRef(Object item) {
            for (int i = 0; i < size; i++) if (data[i] == item) return i;
            return -1;
        }

        private void resize() {
            Object[] bigger = new Object[data.length * 2];
            for (int i = 0; i < size; i++) bigger[i] = data[i];   // copy, O(n)
            data = bigger;
        }

        // Merge sort (top-down, stable): equal elements keep their original order.
        // Split in halves, sort each half, merge the two sorted halves with one pass.
        void sort(Comparator<T> cmp) {
            if (size < 2) return;
            mergeSort(0, size, cmp, new Object[size]);
        }

        @SuppressWarnings("unchecked")
        private void mergeSort(int lo, int hi, Comparator<T> cmp, Object[] tmp) {
            if (hi - lo < 2) return;
            int mid = (lo + hi) >>> 1;
            mergeSort(lo, mid, cmp, tmp);
            mergeSort(mid, hi, cmp, tmp);
            if (cmp.compare((T) data[mid - 1], (T) data[mid]) <= 0) return;   // halves already in order
            int i = lo, j = mid, k = lo;
            while (i < mid && j < hi)                       // take from the right only if strictly smaller
                tmp[k++] = cmp.compare((T) data[j], (T) data[i]) < 0 ? data[j++] : data[i++];
            while (i < mid) tmp[k++] = data[i++];
            while (j < hi) tmp[k++] = data[j++];
            for (k = lo; k < hi; k++) data[k] = tmp[k];
        }

        // Insertion sort (stable). Not used by the system any more.
        @SuppressWarnings("unchecked")
        void insertionSort(Comparator<T> cmp) {
            for (int i = 1; i < size; i++) {
                T key = (T) data[i];
                int j = i - 1;
                while (j >= 0 && cmp.compare((T) data[j], key) > 0) {
                    data[j + 1] = data[j];
                    j--;
                }
                data[j + 1] = key;
            }
        }

        // A new array holding the same elements in the same order.
        DynamicArray<T> copy() {
            DynamicArray<T> c = new DynamicArray<>();
            for (int i = 0; i < size; i++) c.add(get(i));
            return c;
        }

        int size() { return size; }
        int capacity() { return data.length; }
        boolean isEmpty() { return size == 0; }

        @Override
        public Iterator<T> iterator() {
            return new Iterator<T>() {
                int idx = 0;
                public boolean hasNext() { return idx < size; }
                @SuppressWarnings("unchecked")
                public T next() {
                    if (idx >= size) throw new NoSuchElementException();
                    return (T) data[idx++];
                }
            };
        }
    }

    // =====================================================================
    // DATA STRUCTURE 2: Singly linked list - maintenance history of ONE
    // equipment. Append is O(1) (tail pointer); traversal is O(n);
    // remove(report) is O(n) (needed when a report is deleted).
    // The list is Iterable, so it can be read without making a copy.
    // =====================================================================
    static class MaintenanceHistoryList implements Iterable<Report> {
        static class Node {
            Report data;
            Node next;
            Node(Report data) { this.data = data; }
        }
        private Node head, tail;
        private int size;

        void add(Report r) {
            Node n = new Node(r);
            if (head == null) { head = n; tail = n; }
            else { tail.next = n; tail = n; }
            size++;
        }

        // Unlinks this exact report. Returns false if it is not in the list.
        boolean remove(Report r) {
            Node prev = null;
            for (Node cur = head; cur != null; prev = cur, cur = cur.next) {
                if (cur.data == r) {
                    if (prev == null) head = cur.next; else prev.next = cur.next;
                    if (cur == tail) tail = prev;
                    size--;
                    return true;
                }
            }
            return false;
        }

        DynamicArray<Report> traverse() {
            DynamicArray<Report> out = new DynamicArray<>();
            for (Node cur = head; cur != null; cur = cur.next) out.add(cur.data);
            return out;
        }

        @Override
        public Iterator<Report> iterator() {
            return new Iterator<Report>() {
                Node cur = head;
                public boolean hasNext() { return cur != null; }
                public Report next() {
                    if (cur == null) throw new NoSuchElementException();
                    Report r = cur.data;
                    cur = cur.next;
                    return r;
                }
            };
        }

        int size() { return size; }
        boolean isEmpty() { return head == null; }
    }

    // =====================================================================
    // DATA STRUCTURE 3: Priority queue implemented as a BINARY HEAP stored
    // in an array (the repair queue). The root is always the next report:
    //   highest priority first (High > Medium > Low);
    //   equal priority -> lower Report ID (earlier submission) first.
    // For the element at index i: left child 2i+1, right child 2i+2,
    // parent (i-1)/2 (rounded down).
    //   enqueue(r)      O(log n)  add at the end, sift up
    //   dequeue()       O(log n)  take the root, move the last element up, sift down
    //   peek()          O(1)
    //   remove(r)       O(n)      find r in the array, move the last element into its
    //                             place, restore the heap order (O(log n) once found)
    //   update(r)       O(n)      same idea, after r's priority changed in place
    //   displayOrder()  O(n log n) copy the heap and dequeue everything from the copy
    // Space: O(n); the backing array doubles when full.
    // The tie-break uses the Report ID, so the order never depends on the
    // order of the report list.
    // =====================================================================
    static class PriorityRepairQueue {
        private Report[] heap = new Report[8];
        private int size;

        // true if a should be repaired before b
        private static boolean before(Report a, Report b) {
            int pa = priorityValue(a.priority), pb = priorityValue(b.priority);
            return pa < pb || (pa == pb && a.id < b.id);
        }

        void enqueue(Report r) {
            if (size == heap.length) {
                Report[] bigger = new Report[heap.length * 2];
                for (int i = 0; i < size; i++) bigger[i] = heap[i];
                heap = bigger;
            }
            heap[size] = r;
            siftUp(size);
            size++;
        }

        Report dequeue() {
            if (size == 0) throw new NoSuchElementException("Repair queue is empty");
            Report top = heap[0];
            size--;
            heap[0] = heap[size];
            heap[size] = null;
            if (size > 0) siftDown(0);
            return top;
        }

        Report peek() {
            if (size == 0) throw new NoSuchElementException("Repair queue is empty");
            return heap[0];
        }

        private int indexOf(Report r) {
            for (int i = 0; i < size; i++) if (heap[i] == r) return i;
            return -1;
        }

        boolean contains(Report r) { return indexOf(r) >= 0; }

        // Takes one report out of the middle of the heap (cancel, delete). False if not queued.
        boolean remove(Report r) {
            int i = indexOf(r);
            if (i < 0) return false;
            size--;
            if (i == size) { heap[size] = null; return true; }       // it was the last element
            heap[i] = heap[size];
            heap[size] = null;
            siftUp(i);
            siftDown(i);                                             // only one of the two moves anything
            return true;
        }

        // Call after a queued report's priority was changed in place. False if not queued.
        boolean update(Report r) {
            int i = indexOf(r);
            if (i < 0) return false;
            siftUp(i);
            siftDown(i);
            return true;
        }

        private void siftUp(int i) {
            while (i > 0) {
                int parent = (i - 1) / 2;
                if (before(heap[i], heap[parent])) { swap(i, parent); i = parent; }
                else break;
            }
        }

        private void siftDown(int i) {
            while (true) {
                int left = 2 * i + 1, right = 2 * i + 2, best = i;
                if (left < size && before(heap[left], heap[best])) best = left;
                if (right < size && before(heap[right], heap[best])) best = right;
                if (best == i) break;
                swap(i, best);
                i = best;
            }
        }

        private void swap(int a, int b) {
            Report t = heap[a]; heap[a] = heap[b]; heap[b] = t;
        }

        boolean isEmpty() { return size == 0; }
        int size() { return size; }

        // All queued reports in processing order. Works on a copy of the heap,
        // so the real queue is not changed.
        DynamicArray<Report> displayOrder() {
            PriorityRepairQueue copy = new PriorityRepairQueue();
            copy.heap = new Report[heap.length];
            for (int i = 0; i < size; i++) copy.heap[i] = heap[i];
            copy.size = size;
            DynamicArray<Report> out = new DynamicArray<>();
            while (!copy.isEmpty()) out.add(copy.dequeue());
            return out;
        }
    }

    // =====================================================================
    // DATA STRUCTURE 4: Stack (LIFO), linked implementation, generic.
    // push / pop / peek are all O(1); traverse is O(n).
    // =====================================================================
    static class LinkedStack<T> {
        private static class Node<T> {
            T value;
            Node<T> next;
            Node(T value) { this.value = value; }
        }
        private Node<T> top;
        private int size;

        void push(T value) {
            Node<T> n = new Node<>(value);
            n.next = top;
            top = n;
            size++;
        }

        T pop() {
            if (top == null) throw new EmptyStackException();
            T v = top.value;
            top = top.next;
            size--;
            return v;
        }

        T peek() {
            if (top == null) throw new EmptyStackException();
            return top.value;
        }

        boolean isEmpty() { return top == null; }
        int size() { return size; }

        // Reads every item from the top down; does not remove anything.
        DynamicArray<T> traverse() {
            DynamicArray<T> out = new DynamicArray<>();
            for (Node<T> cur = top; cur != null; cur = cur.next) out.add(cur.value);
            return out;
        }
    }

    // =====================================================================
    // DATA STRUCTURE 5: Hash table (separate chaining), generic, String keys.
    //   hash(key)  polynomial hash: h = 31*h + char, for every character
    //   bucket     hash(key) % capacity
    //   Collisions: keys that land in the same bucket are kept in a linked
    //               chain, so lookup compares keys only along that chain.
    //   put / get / remove   O(1) on average, O(n) worst case (one long chain)
    //   Resize: when size > 0.75 * capacity the bucket array doubles and every
    //           entry is rehashed (the modulus changed), keeping chains short.
    // =====================================================================
    static class HashTable<V> {
        private static class Node<V> {
            final String key;
            V value;
            Node<V> next;
            Node(String key, V value, Node<V> next) { this.key = key; this.value = value; this.next = next; }
        }

        private Node<V>[] buckets;
        private int size;
        private int probes;          // key comparisons made by the last get()

        @SuppressWarnings({"unchecked", "rawtypes"})
        HashTable() { buckets = (Node<V>[]) new Node[8]; }

        static int hash(String key) {
            int h = 0;
            for (int i = 0; i < key.length(); i++) h = 31 * h + key.charAt(i);
            return h & 0x7fffffff;                    // keep it non-negative
        }

        int bucketOf(String key) { return hash(key) % buckets.length; }

        V get(String key) {
            probes = 0;
            for (Node<V> n = buckets[bucketOf(key)]; n != null; n = n.next) {
                probes++;
                if (n.key.equals(key)) return n.value;
            }
            return null;
        }

        boolean containsKey(String key) { return get(key) != null; }

        // Adds the pair, or replaces the value if the key already exists.
        void put(String key, V value) {
            int b = bucketOf(key);
            for (Node<V> n = buckets[b]; n != null; n = n.next)
                if (n.key.equals(key)) { n.value = value; return; }
            buckets[b] = new Node<>(key, value, buckets[b]);   // new head of the chain
            size++;
            if (size > buckets.length * 0.75) resize();
        }

        V remove(String key) {
            int b = bucketOf(key);
            Node<V> prev = null;
            for (Node<V> n = buckets[b]; n != null; prev = n, n = n.next) {
                if (n.key.equals(key)) {
                    if (prev == null) buckets[b] = n.next; else prev.next = n.next;
                    size--;
                    return n.value;
                }
            }
            return null;
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private void resize() {
            Node<V>[] old = buckets;
            buckets = (Node<V>[]) new Node[old.length * 2];
            for (Node<V> head : old)
                for (Node<V> n = head; n != null; n = n.next) {
                    int b = bucketOf(n.key);                    // new modulus
                    buckets[b] = new Node<>(n.key, n.value, buckets[b]);
                }
        }

        int size() { return size; }
        int capacity() { return buckets.length; }
        double loadFactor() { return (double) size / buckets.length; }
        int lastProbes() { return probes; }

        int chainLength(int bucket) {
            int c = 0;
            for (Node<V> n = buckets[bucket]; n != null; n = n.next) c++;
            return c;
        }

        int longestChain() {
            int best = 0;
            for (int i = 0; i < buckets.length; i++) best = Math.max(best, chainLength(i));
            return best;
        }

        // Step-by-step explanation of one lookup (for the Lookup screen).
        String trace(String key) {
            int h = hash(key), b = h % buckets.length;
            boolean found = false;
            int compared = 0;
            for (Node<V> n = buckets[b]; n != null; n = n.next) {
                compared++;
                if (n.key.equals(key)) { found = true; break; }
            }
            return "Key \"" + key + "\"\n"
                    + "1. Hash function: h = 31*h + char for each character -> " + h + "\n"
                    + "2. Bucket = " + h + " % " + buckets.length + " = " + b + "\n"
                    + "3. Chain in bucket " + b + " has " + chainLength(b) + " entry(ies); "
                    + compared + " key comparison(s) made\n"
                    + "4. Result: " + (found ? "FOUND" : "NOT FOUND");
        }
    }

    // ---------- data model (Java records + classes) ----------
    // An administrative action: enough information to undo it. Never changes, so it is a record.
    record ActionRecord(int reportId, String oldStatus, String newStatus, String text) { }

    // A login account. LIMITATION: the password is stored as plain text (no salt, no hashing).
    static class Account {
        String username, role, password;
        Account(String username, String role, String password) {
            this.username = username; this.role = role; this.password = password;
        }
    }

    static class Equipment {
        String id, laboratory, status;
        int openCount;                 // number of Pending / In Progress reports (kept up to date, never recounted)
        MaintenanceHistoryList history = new MaintenanceHistoryList();
        Equipment(String id, String laboratory, String status) {
            this.id = id; this.laboratory = laboratory; this.status = status;
        }
    }

    static class Report {
        int id;
        String laboratory, equipmentId, problem, priority, description, reportedBy, date, status;
        String basePriority;           // priority chosen by the reporter (or last edit); "priority" may be aged higher
        String ageFrom;                // when the aging clock started (submission time, or the last priority edit)
        Report(int id, String laboratory, String equipmentId, String problem, String priority,
               String description, String reportedBy, String date, String status) {
            this.id = id; this.laboratory = laboratory; this.equipmentId = equipmentId;
            this.problem = problem; this.priority = priority; this.description = description;
            this.reportedBy = reportedBy; this.date = date; this.status = status;
            this.basePriority = priority; this.ageFrom = date;
        }
    }

    // ---------- global data ----------
    static DynamicArray<Equipment> equipmentList = new DynamicArray<>();
    static DynamicArray<Report> reportList = new DynamicArray<>();     // always in submission order
    static PriorityRepairQueue repairQueue = new PriorityRepairQueue();
    static LinkedStack<ActionRecord> actionHistory = new LinkedStack<>();
    static DynamicArray<Account> accountList = new DynamicArray<>();
    static int nextReportId = 1;
    static int fileLines = 0;                                          // lines currently in reports.txt

    // Hash indexes. The DynamicArrays keep the stored order; the hash tables
    // give O(1) average lookup by key.
    static HashTable<Report> reportIndex = new HashTable<>();          // Report ID -> Report
    static HashTable<Equipment> equipmentIndex = new HashTable<>();    // Equipment ID -> Equipment
    static HashTable<Report> pendingIndex = new HashTable<>();         // Equipment ID + problem -> Pending Report
    static HashTable<Account> accountIndex = new HashTable<>();        // username (lower case) -> Account

    static String equipmentKey(String id) { return id.trim().toUpperCase(); }

    static String pendingKey(String equipmentId, String problem) {
        return equipmentKey(equipmentId) + "|" + problem.trim();
    }

    static void addEquipment(Equipment e) {
        equipmentList.add(e);
        equipmentIndex.put(equipmentKey(e.id), e);
    }

    static void addReport(Report r) {
        reportList.add(r);
        reportIndex.put(String.valueOf(r.id), r);
    }

    // Clears all report and equipment data (used on startup and by the tests).
    static void resetData() {
        equipmentList = new DynamicArray<>();
        reportList = new DynamicArray<>();
        equipmentIndex = new HashTable<>();
        reportIndex = new HashTable<>();
        pendingIndex = new HashTable<>();
        repairQueue = new PriorityRepairQueue();
        actionHistory = new LinkedStack<>();
        nextReportId = 1;
        fileLines = 0;
    }

    static void resetAccounts() {
        accountList = new DynamicArray<>();
        accountIndex = new HashTable<>();
    }

    static Report findReport(int id) { return reportIndex.get(String.valueOf(id)); }

    static Equipment findEquipment(String id) { return equipmentIndex.get(equipmentKey(id)); }

    // Removes the report's key from the duplicate table (only if it still points at this report).
    static void releasePendingKey(Report r) {
        String key = pendingKey(r.equipmentId, r.problem);
        if (pendingIndex.get(key) == r) pendingIndex.remove(key);
    }

    // ---------- helpers ----------
    static int priorityValue(String p) {
        if (p.equals("High")) return 1;
        if (p.equals("Medium")) return 2;
        return 3;
    }

    static String priorityName(int value) {
        if (value <= 1) return "High";
        if (value == 2) return "Medium";
        return "Low";
    }

    static boolean isValidPriority(String p) {
        return p != null && (p.equals("Low") || p.equals("Medium") || p.equals("High"));
    }

    static int statusValue(String s) {
        for (int i = 0; i < STATUSES.length; i++) if (STATUSES[i].equals(s)) return i;
        return STATUSES.length;
    }

    static boolean isOpen(String status) {
        return status.equals(PENDING) || status.equals(IN_PROGRESS);
    }

    // The clock. timeShiftMillis lets the tests move time forward to try priority aging.
    static long timeShiftMillis = 0;
    static long clockMillis() { return System.currentTimeMillis() + timeShiftMillis; }

    static String now() { return new SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date(clockMillis())); }

    static int countByStatus(String status) {
        int c = 0;
        for (Report r : reportList) if (r.status.equals(status)) c++;
        return c;
    }

    // Equipment is "Reported" while it has any open report, otherwise "Working".
    // O(1): it reads the equipment's open-report counter instead of walking its history.
    static void refreshEquipmentStatus(String equipmentId) {
        Equipment eq = findEquipment(equipmentId);
        if (eq == null) return;
        eq.status = eq.openCount > 0 ? "Reported" : "Working";
    }

    // The ONLY place where a stored report's status changes. Keeps the equipment's
    // open-report counter and status in step with the report.
    static void changeStatus(Report r, String newStatus) {
        Equipment eq = findEquipment(r.equipmentId);
        if (eq != null) {
            if (isOpen(r.status) && !isOpen(newStatus)) eq.openCount--;
            else if (!isOpen(r.status) && isOpen(newStatus)) eq.openCount++;
        }
        r.status = newStatus;
        refreshEquipmentStatus(r.equipmentId);
    }

    // Adds a report to its equipment's history (and counts it if it is open).
    static void attachToEquipment(Report r, Equipment eq) {
        eq.history.add(r);
        if (isOpen(r.status)) eq.openCount++;
    }

    // Changes a status, refreshes the equipment status, logs the action on the
    // stack (so it can be undone) and saves.
    static void setStatusAndLog(Report r, String newStatus) {
        String old = r.status;
        changeStatus(r, newStatus);
        actionHistory.push(new ActionRecord(r.id, old, newStatus,
                "[" + now() + "] Report #" + r.id + " (" + r.equipmentId + "): " + old + " -> " + newStatus
                        + " by " + currentUser));
        saveReport(r);
    }

    // Removes every logged action of one report (used when the report is cancelled or deleted,
    // so Undo can never point at a report that no longer matches). O(n).
    static void dropActionsFor(int reportId) {
        DynamicArray<ActionRecord> all = actionHistory.traverse();         // top first
        LinkedStack<ActionRecord> rebuilt = new LinkedStack<>();
        for (int i = all.size() - 1; i >= 0; i--)                          // push oldest first
            if (all.get(i).reportId() != reportId) rebuilt.push(all.get(i));
        actionHistory = rebuilt;
    }

    // PROCESS NEXT: removes the highest-priority Pending report from the heap
    // and marks it In Progress. Returns null if the queue is empty.
    static Report takeNextRepair() {
        applyAging();                         // so the report that has waited longest is not skipped
        if (repairQueue.isEmpty()) return null;
        Report r = repairQueue.dequeue();
        releasePendingKey(r);                 // no longer Pending, so it stops blocking duplicates
        setStatusAndLog(r, IN_PROGRESS);
        return r;
    }

    // Marks an In Progress report Completed. Returns null if OK, otherwise an error message.
    // A report that is In Progress has already left the heap, so the heap is not touched.
    static String completeReport(Report r) {
        if (r == null) return "Report not found.";
        if (!r.status.equals(IN_PROGRESS))
            return "Only an In Progress report can be marked Completed.\n"
                    + "Use TAKE NEXT REPAIR on the Home page to start the next Pending report.";
        setStatusAndLog(r, COMPLETED);
        return null;
    }

    // Returns null if the last admin action can be undone, otherwise the reason it cannot.
    static String undoProblem() {
        if (actionHistory.isEmpty()) return "There is no action to undo.";
        ActionRecord a = actionHistory.peek();
        Report r = findReport(a.reportId());
        if (r == null || !r.status.equals(a.newStatus()))
            return "Cannot undo: Report #" + a.reportId() + " has changed since that action.";
        if (a.oldStatus().equals(PENDING)
                && pendingIndex.containsKey(pendingKey(r.equipmentId, r.problem)))
            return "Cannot undo: a newer Pending report for " + r.equipmentId + " (" + r.problem
                    + ") already exists.";
        return null;
    }

    // Reverses the most recent admin action. Call undoProblem() first.
    static ActionRecord undoLastAction() {
        if (undoProblem() != null) return null;
        ActionRecord a = actionHistory.pop();
        Report r = findReport(a.reportId());
        if (r != null) {
            changeStatus(r, a.oldStatus());
            if (r.status.equals(PENDING)) {                       // back into the queue
                repairQueue.enqueue(r);
                pendingIndex.put(pendingKey(r.equipmentId, r.problem), r);
            }
            saveReport(r);
        }
        return a;
    }

    // Validated report creation. Returns null if OK, otherwise an error message.
    static String validateReport(String laboratory, String equipmentId, String problem,
                                 String priority, String description) {
        if (isBlank(laboratory) || isBlank(equipmentId) || isBlank(problem) || isBlank(priority))
            return "Please fill in all required fields.";
        Equipment eq = findEquipment(equipmentId);
        if (eq == null) return "Equipment ID not found.";
        if (!eq.laboratory.equals(laboratory)) return "That equipment is not in " + laboratory + ".";
        if (!isValidPriority(priority)) return "Priority must be Low, Medium, or High.";
        if (description != null && description.trim().length() > MAX_DESCRIPTION)
            return "Description must not exceed " + MAX_DESCRIPTION + " characters.";
        Report dup = pendingIndex.get(pendingKey(equipmentId, problem));   // O(1) average
        if (dup != null)
            return "Duplicate report: a Pending report for " + eq.id + " with the problem \"" + problem
                    + "\" already exists (Report #" + dup.id + ").";
        return null;
    }

    static boolean isBlank(String s) { return s == null || s.trim().isEmpty(); }

    static String cleanDescription(String d) {
        return (d == null ? "" : d.trim()).replace('\n', ' ').replace('\r', ' ');
    }

    // Creates and stores a report. Call validateReport() first.
    static Report createReport(String laboratory, String equipmentId, String problem,
                               String priority, String description, String reporter) {
        Equipment eq = findEquipment(equipmentId);
        Report r = new Report(nextReportId++, laboratory, eq.id, problem, priority,
                cleanDescription(description), reporter, now(), PENDING);
        addReport(r);
        pendingIndex.put(pendingKey(r.equipmentId, r.problem), r);
        repairQueue.enqueue(r);
        attachToEquipment(r, eq);
        refreshEquipmentStatus(r.equipmentId);
        saveReport(r);
        return r;
    }

    // ---------------------------------------------------------------------
    // EDIT / CANCEL / DELETE
    // Who may do what:
    //   edit    a Pending report; the instructor who submitted it, or an admin
    //   cancel  a Pending report; the instructor who submitted it, or an admin
    //   delete  any report; admin only (the GUI asks for confirmation)
    // A report that is In Progress or Completed cannot be edited or cancelled.
    // ---------------------------------------------------------------------

    // Changes the problem, priority and description of a Pending report.
    // Returns null if OK, otherwise an error message. Nothing changes on an error.
    static String editReport(Report r, String problem, String priority, String description,
                             String username, boolean admin) {
        if (r == null) return "Report not found.";
        if (!admin && !r.reportedBy.equals(username)) return "You can only edit your own reports.";
        if (!r.status.equals(PENDING)) return "Only a Pending report can be edited.";
        if (isBlank(problem) || isBlank(priority)) return "Please fill in all required fields.";
        if (!isValidPriority(priority)) return "Priority must be Low, Medium, or High.";
        if (description != null && description.trim().length() > MAX_DESCRIPTION)
            return "Description must not exceed " + MAX_DESCRIPTION + " characters.";
        if (!problem.equals(r.problem)) {
            Report dup = pendingIndex.get(pendingKey(r.equipmentId, problem));
            if (dup != null && dup != r)
                return "Duplicate report: a Pending report for " + r.equipmentId + " with the problem \""
                        + problem + "\" already exists (Report #" + dup.id + ").";
            releasePendingKey(r);                                  // old key out, new key in
            r.problem = problem;
            pendingIndex.put(pendingKey(r.equipmentId, r.problem), r);
        }
        r.description = cleanDescription(description);
        if (!priority.equals(r.priority)) {                        // new priority: restart the aging clock
            r.priority = priority;
            r.basePriority = priority;
            r.ageFrom = now();
            repairQueue.update(r);                                 // restore the heap order
        }
        saveReport(r);
        return null;
    }

    // Cancels a Pending report: it leaves the queue and stops blocking duplicates.
    static String cancelReport(Report r, String username, boolean admin) {
        if (r == null) return "Report not found.";
        if (!admin && !r.reportedBy.equals(username)) return "You can only cancel your own reports.";
        if (!r.status.equals(PENDING)) return "Only a Pending report can be cancelled.";
        repairQueue.remove(r);
        releasePendingKey(r);
        changeStatus(r, CANCELLED);
        dropActionsFor(r.id);
        saveReport(r);
        return null;
    }

    // Deletes a report completely: array, hash tables, queue, history list and file.
    static String deleteReport(Report r) {
        if (r == null) return "Report not found.";
        if (r.status.equals(PENDING)) {
            repairQueue.remove(r);
            releasePendingKey(r);
        }
        Equipment eq = findEquipment(r.equipmentId);
        if (eq != null) {
            eq.history.remove(r);
            if (isOpen(r.status)) eq.openCount--;
            refreshEquipmentStatus(eq.id);
        }
        reportIndex.remove(String.valueOf(r.id));
        int index = reportList.indexOfRef(r);
        if (index >= 0) reportList.removeAt(index);
        dropActionsFor(r.id);
        saveDeletion(r.id);
        return null;
    }

    // ---------------------------------------------------------------------
    // PRIORITY AGING
    // A Pending report is promoted one level (Low -> Medium -> High) for every
    // agingMillis it has waited since its aging clock started. basePriority never
    // changes; priority is basePriority raised by the number of periods waited.
    // Every promotion re-orders the heap, so a Low report cannot wait forever.
    // ---------------------------------------------------------------------
    static long agingMillis = 24L * 60 * 60 * 1000;      // one level per 24 hours

    static long parseTime(String text) {
        try { return new SimpleDateFormat("yyyy-MM-dd HH:mm").parse(text).getTime(); }
        catch (ParseException e) { return clockMillis(); }    // unreadable date: no aging
    }

    // The priority a Pending report should have right now.
    static String agedPriority(Report r) {
        long waited = clockMillis() - parseTime(r.ageFrom);
        if (waited <= 0) return r.basePriority;
        long levels = waited / agingMillis;
        return priorityName((int) Math.max(1, priorityValue(r.basePriority) - levels));
    }

    // Promotes every Pending report that has waited long enough. Returns how many changed. O(n).
    static int applyAging() {
        int changed = 0;
        for (Report r : reportList) {
            if (!r.status.equals(PENDING)) continue;
            String aged = agedPriority(r);
            if (!aged.equals(r.priority)) {
                r.priority = aged;
                repairQueue.update(r);
                saveReport(r);
                changed++;
            }
        }
        return changed;
    }

    // ---------------------------------------------------------------------
    // ACCOUNTS (login, registration, management)
    // ---------------------------------------------------------------------
    // LIMITATION: passwords are stored as plain text in users.txt. There is no salt and no
    // hashing, so anyone who can open the file can read every password. A real deployment
    // must store salted password hashes instead.
    static String accountKey(String username) { return username.trim().toLowerCase(); }

    static Account findAccount(String username) {
        return username == null ? null : accountIndex.get(accountKey(username));
    }

    static String validateUsername(String u) {
        if (u == null || !u.trim().matches("[A-Za-z0-9._-]{3,20}"))
            return "Username must be 3-20 characters: letters, digits, dot, underscore or hyphen.";
        return null;
    }

    static String validatePassword(String p) {
        if (p == null || p.length() < 4) return "Password must be at least 4 characters.";
        if (p.length() > 50) return "Password must not exceed 50 characters.";
        if (p.indexOf('|') >= 0) return "Password must not contain the | character.";
        return null;
    }

    static void storeAccount(String username, String role, String password) {
        Account a = new Account(accountKey(username), role, password);
        accountList.add(a);
        accountIndex.put(a.username, a);
    }

    // Creates an account. Returns null if OK, otherwise an error message.
    static String registerAccount(String username, String password, String confirm, String role) {
        String error = validateUsername(username);
        if (error != null) return error;
        error = validatePassword(password);
        if (error != null) return error;
        if (!password.equals(confirm)) return "Passwords do not match.";
        if (!ROLE_INSTRUCTOR.equals(role) && !ROLE_ADMIN.equals(role)) return "Unknown role.";
        if (findAccount(username) != null) return "That username is already taken.";    // O(1) average
        storeAccount(username, role, password);
        saveAccounts();
        return null;
    }

    // Returns the account if the username and password are right, otherwise null.
    static Account authenticate(String username, String password) {
        Account a = findAccount(username);
        if (a == null || password == null) return null;
        return a.password.equals(password) ? a : null;
    }

    static String changePassword(Account a, String oldPassword, String newPassword, String confirm) {
        if (a == null) return "Account not found.";
        if (authenticate(a.username, oldPassword) == null) return "The current password is wrong.";
        String error = validatePassword(newPassword);
        if (error != null) return error;
        if (!newPassword.equals(confirm)) return "Passwords do not match.";
        a.password = newPassword;
        saveAccounts();
        return null;
    }

    // Admin: sets a new password without knowing the old one.
    static String resetPassword(String username, String newPassword) {
        Account a = findAccount(username);
        if (a == null) return "Account not found.";
        String error = validatePassword(newPassword);
        if (error != null) return error;
        a.password = newPassword;
        saveAccounts();
        return null;
    }

    static int countAdmins() {
        int c = 0;
        for (Account a : accountList) if (a.role.equals(ROLE_ADMIN)) c++;
        return c;
    }

    // Admin: removes an account. The account's reports stay in the system.
    static String deleteAccount(String username, String actingUsername) {
        Account a = findAccount(username);
        if (a == null) return "Account not found.";
        if (a.username.equals(accountKey(actingUsername))) return "You cannot delete the account you are logged in with.";
        if (a.role.equals(ROLE_ADMIN) && countAdmins() <= 1) return "The last Admin account cannot be deleted.";
        accountList.removeAt(accountList.indexOfRef(a));
        accountIndex.remove(a.username);
        saveAccounts();
        return null;
    }

    // users.txt: username|role|password
    static void saveAccounts() {
        try (PrintWriter w = new PrintWriter(new FileWriter(userFile))) {
            for (Account a : accountList) w.println(a.username + "|" + a.role + "|" + a.password);
        } catch (IOException e) {
            if (frame != null) JOptionPane.showMessageDialog(frame, "Could not save accounts.");
        }
    }

    // Loads the accounts. If there is no usable file, the two demo accounts are created.
    static void loadAccounts() {
        resetAccounts();
        File f = new File(userFile);
        if (f.exists()) {
            try (BufferedReader br = new BufferedReader(new FileReader(f))) {
                String line;
                while ((line = br.readLine()) != null) {
                    String[] d = line.split("\\|", -1);
                    if (d.length != 3 || validateUsername(d[0]) != null || validatePassword(d[2]) != null) continue;
                    if (!ROLE_INSTRUCTOR.equals(d[1]) && !ROLE_ADMIN.equals(d[1])) continue;
                    if (accountIndex.containsKey(accountKey(d[0]))) continue;
                    Account a = new Account(accountKey(d[0]), d[1], d[2]);
                    accountList.add(a);
                    accountIndex.put(a.username, a);
                }
            } catch (IOException e) {
                System.out.println("Could not load accounts.");
            }
        }
        if (accountList.isEmpty() || countAdmins() == 0) {            // first run: demo accounts
            if (findAccount("instructor") == null) storeAccount("instructor", ROLE_INSTRUCTOR, "1234");
            if (findAccount("admin") == null) storeAccount("admin", ROLE_ADMIN, "1234");
            saveAccounts();
        }
    }

    // ---------- startup ----------
    static void initializeEquipment() {
        int number = 1;
        for (String lab : LABS)
            for (int i = 1; i <= 10; i++)
                addEquipment(new Equipment(String.format("PC-%02d", number++), lab, "Working"));
    }

    // ---------------------------------------------------------------------
    // SAVING AND LOADING reports.txt
    // reports.txt is an append-only log. A change writes ONE line (the new version of
    // that report), so a save costs O(1) instead of rewriting the whole file:
    //   <id>|lab|equipment|problem|priority|description|by|date|status|basePriority|ageFrom
    //   <id>|DELETED                     (the report was deleted)
    // On load the LAST line for an ID wins, and a DELETED line removes the ID.
    // When the log holds more than twice as many lines as there are reports, it is
    // compacted: rewritten once with one line per report.
    // Files from the earlier versions (9 columns) still load.
    // ---------------------------------------------------------------------
    static String reportLine(Report r) {
        return r.id + "|" + r.laboratory + "|" + r.equipmentId + "|" + r.problem + "|"
                + r.priority + "|" + r.description.replace("|", "/") + "|" + r.reportedBy + "|"
                + r.date + "|" + r.status + "|" + r.basePriority + "|" + r.ageFrom;
    }

    static void appendLine(String line) {
        try (PrintWriter w = new PrintWriter(new FileWriter(reportFile, true))) {
            w.println(line);
            fileLines++;
        } catch (IOException e) {
            if (frame != null) JOptionPane.showMessageDialog(frame, "Could not save reports.");
            return;
        }
        if (fileLines > 2 * reportList.size() + 50) saveReports();          // compact the log
    }

    static void saveReport(Report r) { appendLine(reportLine(r)); }

    static void saveDeletion(int id) { appendLine(id + "|" + DELETED); }

    // Full rewrite: one line per report. Used only to compact the log.
    static void saveReports() {
        try (PrintWriter w = new PrintWriter(new FileWriter(reportFile))) {
            for (Report r : reportList) w.println(reportLine(r));
            fileLines = reportList.size();
        } catch (IOException e) {
            if (frame != null) JOptionPane.showMessageDialog(frame, "Could not save reports.");
        }
    }

    // Loads reports from the log. Rows are sorted by Report ID first (merge sort), so
    // histories and the heap are rebuilt in submission order even if the file is out of order.
    static void loadReports() {
        File f = new File(reportFile);
        if (!f.exists()) return;
        DynamicArray<Report> rows = new DynamicArray<>();
        HashTable<Report> latest = new HashTable<>();                 // Report ID -> last version in the log
        int lines = 0;
        int maxId = 0;                                                // largest ID ever used, deleted ones included
        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.trim().isEmpty()) continue;
                lines++;
                String[] d = line.split("\\|", -1);
                if (d.length == 2 && d[1].equals(DELETED)) {
                    latest.remove(d[0]);
                    try { maxId = Math.max(maxId, Integer.parseInt(d[0])); } catch (NumberFormatException ex) { /* ignore */ }
                    continue;
                }
                if (d.length < 9) continue;                       // skip incomplete lines
                int id;
                try { id = Integer.parseInt(d[0]); } catch (NumberFormatException ex) { continue; }
                maxId = Math.max(maxId, id);
                String status = (d[8].equals("Resolved") || d[8].equals("Closed")) ? COMPLETED : d[8]; // older files
                if (statusValue(status) == STATUSES.length) continue;      // unknown status
                if (!isValidPriority(d[4])) continue;                      // bad priority
                String reporter = d[6].equals(ROLE_INSTRUCTOR) ? "instructor" : d[6];   // older files stored the role
                Report row = new Report(id, d[1], d[2], d[3], d[4], d[5], reporter, d[7], status);
                if (d.length >= 11 && isValidPriority(d[9])) { row.basePriority = d[9]; row.ageFrom = d[10]; }
                rows.add(row);
                latest.put(String.valueOf(id), row);
            }
        } catch (IOException e) {
            System.out.println("Could not load reports.");
        }
        rows.sort(Comparator.comparingInt(r -> r.id));
        for (Report r : rows) {
            if (latest.get(String.valueOf(r.id)) != r) continue;           // replaced by a later line, or deleted
            Equipment eq = findEquipment(r.equipmentId);
            if (eq == null || findReport(r.id) != null) continue;          // bad or duplicate row
            addReport(r);
            attachToEquipment(r, eq);
            if (r.id >= nextReportId) nextReportId = r.id + 1;
            if (r.status.equals(PENDING)) {
                String key = pendingKey(r.equipmentId, r.problem);
                if (!pendingIndex.containsKey(key)) pendingIndex.put(key, r);
                repairQueue.enqueue(r);
            }
        }
        for (Equipment eq : equipmentList) refreshEquipmentStatus(eq.id);
        if (maxId >= nextReportId) nextReportId = maxId + 1;           // a deleted ID is never handed out again
        fileLines = lines;
        if (lines > 2 * reportList.size() + 50) saveReports();             // compact an over-long log
    }



    // =====================================================================
    // GUI (sidebar layout, stat cards, blue-titled panels, styled tables)
    // =====================================================================

    // Merge sort on a COPY of the report array, so reportList itself always
    // stays in submission order (this keeps the saved file and histories in order).
    static DynamicArray<Report> sortedReports(String criterion) {
        Comparator<Report> cmp;
        switch (criterion) {
            case "Equipment ID": cmp = Comparator.comparing(r -> r.equipmentId); break;
            case "Priority": cmp = Comparator.comparingInt(r -> priorityValue(r.priority)); break;
            case "Status": cmp = Comparator.comparingInt(r -> statusValue(r.status)); break;
            case "Date": cmp = Comparator.comparing(r -> r.date); break;
            default: cmp = Comparator.comparingInt(r -> r.id);
        }
        DynamicArray<Report> view = reportList.copy();
        view.sort(cmp);
        return view;
    }

    static JPanel contentHolder;
    static DynamicArray<JPanel> navPanels = new DynamicArray<>();
    static DynamicArray<String> navNames = new DynamicArray<>();

    public static void main(String[] args) {
        initializeEquipment();
        loadAccounts();
        loadReports();
        applyAging();
        SwingUtilities.invokeLater(() -> {
            frame = new JFrame("LabSync");
            frame.setSize(1100, 720);
            frame.setMinimumSize(new Dimension(920, 600));
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setLocationRelativeTo(null);
            showLogin();
            frame.setVisible(true);
        });
    }

    // ---------------------------------------------------------------------
    // LOGIN
    // ---------------------------------------------------------------------
    static void showLogin() {
        currentUser = null;
        currentRole = null;
        JPanel root = new JPanel(new GridLayout(1, 2));

        JPanel brand = new JPanel();
        brand.setBackground(BLUE);
        brand.setLayout(new BoxLayout(brand, BoxLayout.Y_AXIS));
        brand.add(Box.createVerticalGlue());
        JLabel logo = new JLabel("LabSync");
        logo.setFont(new Font(FONT, Font.BOLD, 46));
        logo.setForeground(WHITE);
        logo.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel tag = new JLabel("Computer Laboratory Maintenance System");
        tag.setFont(new Font(FONT, Font.PLAIN, 15));
        tag.setForeground(new Color(220, 235, 250));
        tag.setAlignmentX(Component.CENTER_ALIGNMENT);
        brand.add(logo);
        brand.add(Box.createVerticalStrut(8));
        brand.add(tag);
        brand.add(Box.createVerticalGlue());

        JPanel right = new JPanel(new GridBagLayout());
        right.setBackground(WHITE);
        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));

        JLabel signIn = new JLabel("Sign in");
        signIn.setFont(new Font(FONT, Font.BOLD, 28));
        signIn.setForeground(TEXT);
        signIn.setAlignmentX(Component.LEFT_ALIGNMENT);
        JTextField username = new JTextField();
        styleField(username);
        JPasswordField password = new JPasswordField();
        styleField(password);
        JButton login = new JButton("LOGIN");
        formatButton(login);
        login.setMaximumSize(new Dimension(320, 42));
        login.setAlignmentX(Component.LEFT_ALIGNMENT);
        JButton register = new JButton("CREATE INSTRUCTOR ACCOUNT");
        formatButton(register);
        register.setBackground(DARK_BLUE);
        register.setMaximumSize(new Dimension(320, 38));
        register.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel demo = new JLabel("<html>Demo accounts (first run):<br>Instructor: instructor / 1234<br>Admin/Office: admin / 1234</html>");
        demo.setFont(new Font(FONT, Font.PLAIN, 12));
        demo.setForeground(MUTED);
        demo.setAlignmentX(Component.LEFT_ALIGNMENT);

        form.add(signIn);
        form.add(Box.createVerticalStrut(24));
        form.add(fieldLabel("Username"));
        form.add(username);
        form.add(Box.createVerticalStrut(14));
        form.add(fieldLabel("Password"));
        form.add(password);
        form.add(Box.createVerticalStrut(24));
        form.add(login);
        form.add(Box.createVerticalStrut(10));
        form.add(register);
        form.add(Box.createVerticalStrut(22));
        form.add(demo);
        right.add(form);
        root.add(brand);
        root.add(right);

        login.addActionListener(e -> {
            Account a = authenticate(username.getText(), new String(password.getPassword()));
            if (a == null) {
                JOptionPane.showMessageDialog(frame, "Invalid username or password.");
                return;
            }
            currentUser = a.username;
            currentRole = a.role;
            showShell();
        });
        register.addActionListener(e -> showNewAccountDialog(false));
        setScreen(root);
        frame.getRootPane().setDefaultButton(login);
    }

    static JLabel fieldLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(new Font(FONT, Font.PLAIN, 13));
        l.setForeground(TEXT);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        l.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
        return l;
    }

    static void styleField(JTextField f) {
        f.setMaximumSize(new Dimension(320, 36));
        f.setPreferredSize(new Dimension(320, 36));
        f.setAlignmentX(Component.LEFT_ALIGNMENT);
        f.setFont(new Font(FONT, Font.PLAIN, 14));
        f.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_C),
                BorderFactory.createEmptyBorder(0, 8, 0, 8)));
    }

    // Registration form. From the login screen only Instructor accounts can be created;
    // an Admin (User Management) can also choose the Admin role. Returns true if created.
    static boolean showNewAccountDialog(boolean chooseRole) {
        JTextField user = new JTextField(16);
        JPasswordField pw = new JPasswordField(16);
        JPasswordField pw2 = new JPasswordField(16);
        JComboBox<String> roleBox = new JComboBox<>(new String[]{ROLE_INSTRUCTOR, ROLE_ADMIN});
        JPanel p = new JPanel(new GridLayout(0, 1, 0, 6));
        p.add(new JLabel("Username (3-20 letters, digits, . _ -)"));
        p.add(user);
        p.add(new JLabel("Password (at least 4 characters)"));
        p.add(pw);
        p.add(new JLabel("Confirm password"));
        p.add(pw2);
        if (chooseRole) { p.add(new JLabel("Role")); p.add(roleBox); }
        if (JOptionPane.showConfirmDialog(frame, p, chooseRole ? "Add User" : "Create Instructor Account",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return false;
        String role = chooseRole ? (String) roleBox.getSelectedItem() : ROLE_INSTRUCTOR;
        String error = registerAccount(user.getText(), new String(pw.getPassword()),
                new String(pw2.getPassword()), role);
        JOptionPane.showMessageDialog(frame, error != null ? error
                : "Account \"" + accountKey(user.getText()) + "\" created" + (chooseRole ? "." : ". You can now log in."));
        return error == null;
    }

    static String askPassword(String message) {
        JPasswordField pw = new JPasswordField(16);
        JPanel p = new JPanel(new GridLayout(0, 1, 0, 6));
        p.add(new JLabel(message));
        p.add(pw);
        if (JOptionPane.showConfirmDialog(frame, p, "Password", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return null;
        return new String(pw.getPassword());
    }

    static void showChangePasswordDialog() {
        JPasswordField oldPw = new JPasswordField(16), newPw = new JPasswordField(16), newPw2 = new JPasswordField(16);
        JPanel p = new JPanel(new GridLayout(0, 1, 0, 6));
        p.add(new JLabel("Current password"));
        p.add(oldPw);
        p.add(new JLabel("New password (at least 4 characters)"));
        p.add(newPw);
        p.add(new JLabel("Confirm new password"));
        p.add(newPw2);
        if (JOptionPane.showConfirmDialog(frame, p, "Change Password", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        String error = changePassword(findAccount(currentUser), new String(oldPw.getPassword()),
                new String(newPw.getPassword()), new String(newPw2.getPassword()));
        JOptionPane.showMessageDialog(frame, error != null ? error : "Password changed.");
    }

    // ---------------------------------------------------------------------
    // MAIN SHELL: SIDEBAR + CONTENT
    // ---------------------------------------------------------------------
    static boolean isAdmin() { return ROLE_ADMIN.equals(currentRole); }

    static void showShell() {
        frame.getRootPane().setDefaultButton(null);
        JPanel root = new JPanel(new BorderLayout());
        root.add(buildSidebar(), BorderLayout.WEST);
        contentHolder = new JPanel(new BorderLayout());
        contentHolder.setBackground(PAGE_BG);
        root.add(contentHolder, BorderLayout.CENTER);
        setScreen(root);
        openPage("Home");
    }

    static String[][] navSpec() {
        if (isAdmin()) {
            return new String[][]{
                    {"\u2302", "Home"},
                    {"\u2630", "Maintenance Reports"},
                    {"\u2315", "Equipment Status"},
                    {"\u2756", "User Management"}
            };
        }
        return new String[][]{
                {"⌂", "Home"},
                {"✎", "Report Equipment"},
                {"☰", "My Reports"}
        };
    }

    static JPanel buildSidebar() {
        navPanels = new DynamicArray<>();
        navNames = new DynamicArray<>();

        JPanel sidebar = new JPanel();
        sidebar.setBackground(SIDEBAR_BG);
        sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));
        sidebar.setPreferredSize(new Dimension(250, 0));
        sidebar.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, BORDER_C));

        JPanel brand = new JPanel();
        brand.setOpaque(false);
        brand.setLayout(new BoxLayout(brand, BoxLayout.Y_AXIS));
        brand.setBorder(BorderFactory.createEmptyBorder(22, 22, 18, 22));
        brand.setAlignmentX(Component.LEFT_ALIGNMENT);
        brand.setMaximumSize(new Dimension(Integer.MAX_VALUE, 90));
        JLabel logo = new JLabel("LabSync");
        logo.setFont(new Font(FONT, Font.BOLD, 26));
        logo.setForeground(BLUE);
        JLabel role = new JLabel((isAdmin() ? "Admin / Office" : "Instructor") + " - " + currentUser);
        role.setFont(new Font(FONT, Font.PLAIN, 12));
        role.setForeground(MUTED);
        brand.add(logo);
        brand.add(role);
        sidebar.add(brand);

        for (String[] item : navSpec()) {
            final String label = item[1];
            JPanel nav = makeNavItem(item[0], label, () -> openPage(label));
            navPanels.add(nav);
            navNames.add(label);
            sidebar.add(nav);
        }
        sidebar.add(Box.createVerticalGlue());
        sidebar.add(makeNavItem("\u2699", "Change Password", () -> showChangePasswordDialog()));
        sidebar.add(makeNavItem("⇦", "Logout", () -> showLogin()));
        return sidebar;
    }

    static JPanel makeNavItem(String icon, String label, Runnable action) {
        JPanel item = new JPanel(new BorderLayout());
        item.setBackground(SIDEBAR_BG);
        item.setAlignmentX(Component.LEFT_ALIGNMENT);
        item.setPreferredSize(new Dimension(250, 46));
        item.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
        item.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setNavSelected(item, false);

        JLabel iconLabel = new JLabel(icon, SwingConstants.CENTER);
        iconLabel.setFont(new Font("Dialog", Font.PLAIN, 16));
        iconLabel.setForeground(new Color(90, 96, 104));
        iconLabel.setPreferredSize(new Dimension(52, 46));
        JLabel text = new JLabel(label);
        text.setFont(new Font(FONT, Font.PLAIN, 14));
        text.setForeground(TEXT);
        item.add(iconLabel, BorderLayout.WEST);
        item.add(text, BorderLayout.CENTER);

        item.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) { action.run(); }
            public void mouseEntered(MouseEvent e) {
                if (!item.getBackground().equals(WHITE)) item.setBackground(new Color(233, 236, 240));
            }
            public void mouseExited(MouseEvent e) {
                if (!item.getBackground().equals(WHITE)) item.setBackground(SIDEBAR_BG);
            }
        });
        return item;
    }

    static void setNavSelected(JPanel item, boolean selected) {
        item.setBackground(selected ? WHITE : SIDEBAR_BG);
        item.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, GRID),
                BorderFactory.createMatteBorder(0, 0, 0, 4, selected ? BLUE : item.getBackground())));
    }

    // Role check: a page may be opened only if it is in the logged-in role's menu.
    static boolean pageAllowed(String name) {
        for (String[] item : navSpec()) if (item[1].equals(name)) return true;
        return false;
    }

    static void openPage(String name) {
        if (!pageAllowed(name)) {
            JOptionPane.showMessageDialog(frame, "Access denied: that page is not available for your role.");
            name = "Home";
        }
        if (isAdmin()) applyAging();                              // keep the queue order current
        JComponent page;
        switch (name) {
            case "Report Equipment": page = reportFormPage(); break;
            case "My Reports": page = instructorReportsPage(); break;
            case "Maintenance Reports": page = adminReportsPage(); break;
            case "Equipment Status": page = equipmentStatusPage(); break;
            case "User Management": page = userManagementPage(); break;
            default: page = homePage();
        }
        showPage(name, page);
    }

    // Shows a page and highlights the sidebar entry it belongs to.
    static void showPage(String navName, JComponent page) {
        for (int i = 0; i < navNames.size(); i++)
            setNavSelected(navPanels.get(i), navNames.get(i).equals(navName));
        contentHolder.removeAll();
        contentHolder.add(page, BorderLayout.CENTER);
        contentHolder.revalidate();
        contentHolder.repaint();
    }

    // ---------------------------------------------------------------------
    // PAGES
    // ---------------------------------------------------------------------
    static int countMine(String status) {
        int c = 0;
        for (Report r : reportList)
            if (r.reportedBy.equals(currentUser) && (status == null || r.status.equals(status))) c++;
        return c;
    }

    static int countOpenReports(String equipmentId) {
        Equipment eq = findEquipment(equipmentId);              // hash lookup
        return eq == null ? 0 : eq.openCount;                   // O(1): no history walk, no copy
    }

    static JComponent homePage() {
        boolean admin = isAdmin();
        JPanel cards = new JPanel(new GridLayout(1, 4, 14, 0));
        cards.setOpaque(false);
        cards.setPreferredSize(new Dimension(0, 90));
        if (admin) {
            cards.add(statCard("Pending", countByStatus(PENDING), ORANGE));
            cards.add(statCard("In Progress", countByStatus(IN_PROGRESS), BLUE));
            cards.add(statCard("Completed", countByStatus(COMPLETED), GREEN));
            cards.add(statCard("Equipment Reported", countReportedEquipment(), RED));
        } else {
            cards.add(statCard("My Reports", countMine(null), DARK_BLUE));
            cards.add(statCard("Pending", countMine(PENDING), ORANGE));
            cards.add(statCard("In Progress", countMine(IN_PROGRESS), BLUE));
            cards.add(statCard("Completed", countMine(COMPLETED), GREEN));
        }

        JPanel section;
        if (admin) {
            section = repairQueueSection();
        } else {
            DefaultTableModel model = readOnlyModel(new String[]{"ID", "Equipment", "Problem", "Priority", "Status", "Date"});
            DynamicArray<Report> mine = new DynamicArray<>();
            for (Report r : reportList) if (r.reportedBy.equals(currentUser)) mine.add(r);
            int n = 0;
            for (int i = mine.size() - 1; i >= 0 && n < 5; i--, n++) {
                Report r = mine.get(i);
                model.addRow(new Object[]{r.id, r.equipmentId, r.problem, r.priority, r.status, r.date});
            }
            section = section("Recent Reports", new JScrollPane(createTable(model)), footerBar(new JLabel(viewText(n))));
        }

        JPanel content = new JPanel(new BorderLayout(0, 16));
        content.setOpaque(false);
        content.add(cards, BorderLayout.NORTH);
        content.add(section, BorderLayout.CENTER);
        return pageWrap(admin ? "Welcome, Admin!" : "Welcome, Instructor!",
                admin ? "Active repair reports waiting for action, in the order received."
                        : "Here is an overview of your maintenance reports.", content);
    }

    static JComponent reportFormPage() {
        JComboBox<String> labBox = new JComboBox<>(LABS);
        JComboBox<String> equipmentBox = new JComboBox<>();
        JComboBox<String> problemBox = new JComboBox<>(PROBLEMS);
        JComboBox<String> priorityBox = new JComboBox<>(new String[]{"Low", "Medium", "High"});
        JTextArea description = new JTextArea(5, 20);
        description.setLineWrap(true);
        description.setWrapStyleWord(true);
        description.setFont(new Font(FONT, Font.PLAIN, 13));
        JScrollPane descScroll = new JScrollPane(description);

        Runnable fillEquipment = () -> {                // only the PCs of the chosen lab
            equipmentBox.removeAllItems();
            String lab = (String) labBox.getSelectedItem();
            for (Equipment eq : equipmentList) if (eq.laboratory.equals(lab)) equipmentBox.addItem(eq.id);
        };
        labBox.addActionListener(e -> fillEquipment.run());
        fillEquipment.run();

        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(WHITE);
        form.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        addFormRow(form, 0, "Laboratory:", labBox, 32);
        addFormRow(form, 1, "Equipment ID:", equipmentBox, 32);
        addFormRow(form, 2, "Problem:", problemBox, 32);
        addFormRow(form, 3, "Priority (chosen by you):", priorityBox, 32);
        addFormRow(form, 4, "Description (optional):", descScroll, 120);

        JButton submit = new JButton("SUBMIT REPORT");
        formatButton(submit);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        buttons.setOpaque(false);
        buttons.add(submit);
        GridBagConstraints gc = new GridBagConstraints();
        gc.gridx = 1; gc.gridy = 5; gc.anchor = GridBagConstraints.WEST;
        gc.insets = new Insets(10, 0, 0, 0);
        form.add(buttons, gc);
        GridBagConstraints filler = new GridBagConstraints();
        filler.gridx = 0; filler.gridy = 6; filler.weighty = 1; filler.gridwidth = 2;
        form.add(Box.createGlue(), filler);

        submit.addActionListener(e -> {
            if (equipmentBox.getSelectedItem() == null) {
                JOptionPane.showMessageDialog(frame, "Please select equipment."); return;
            }
            String lab = labBox.getSelectedItem().toString();
            String eqId = equipmentBox.getSelectedItem().toString();
            String problem = problemBox.getSelectedItem().toString();
            String priority = priorityBox.getSelectedItem().toString();
            String error = validateReport(lab, eqId, problem, priority, description.getText());
            if (error != null) { JOptionPane.showMessageDialog(frame, error); return; }
            int open = countOpenReports(eqId);
            if (open > 0) {                                  // a different problem is already open
                int choice = JOptionPane.showConfirmDialog(frame,
                        "This PC already has " + open + " open report" + (open > 1 ? "s" : "")
                                + " (not yet completed) for other problems.\n\nDo you still want to submit another report for "
                                + eqId + "?",
                        "This PC already has an open report",
                        JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                if (choice != JOptionPane.YES_OPTION) return;
            }
            Report r = createReport(lab, eqId, problem, priority, description.getText(), currentUser);
            JOptionPane.showMessageDialog(frame, "Report submitted successfully!\n\nReport ID: #" + r.id
                    + "\nPriority: " + r.priority + "\n\nIt has been added to the repair queue.");
            openPage("My Reports");
        });
        return pageWrap("Report Problem", "Fill in the details of the broken equipment.",
                section("Report Broken Equipment", form, null));
    }

    // The report currently selected in a table whose first column is the Report ID (or null).
    static Report selectedReport(JTable table, DefaultTableModel model) {
        int row = table.getSelectedRow();
        if (row < 0) return null;
        return findReport(Integer.parseInt(model.getValueAt(row, 0).toString()));
    }

    // Edit dialog shared by both roles. Returns true if the report was changed.
    static boolean showEditDialog(Report r) {
        JComboBox<String> problemBox = new JComboBox<>(PROBLEMS);
        problemBox.setSelectedItem(r.problem);
        JComboBox<String> priorityBox = new JComboBox<>(new String[]{"Low", "Medium", "High"});
        priorityBox.setSelectedItem(r.priority);
        JTextArea desc = new JTextArea(r.description, 4, 28);
        desc.setLineWrap(true);
        desc.setWrapStyleWord(true);
        JPanel p = new JPanel(new GridLayout(0, 1, 0, 6));
        p.add(new JLabel("Equipment: " + r.equipmentId + " (" + r.laboratory + ")"));
        p.add(new JLabel("Problem"));
        p.add(problemBox);
        p.add(new JLabel("Priority (changing it restarts priority aging)"));
        p.add(priorityBox);
        p.add(new JLabel("Description"));
        p.add(new JScrollPane(desc));
        if (JOptionPane.showConfirmDialog(frame, p, "Edit Report #" + r.id, JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return false;
        String error = editReport(r, (String) problemBox.getSelectedItem(), (String) priorityBox.getSelectedItem(),
                desc.getText(), currentUser, isAdmin());
        JOptionPane.showMessageDialog(frame, error != null ? error : "Report #" + r.id + " updated.");
        return error == null;
    }

    static JComponent instructorReportsPage() {
        DefaultTableModel model = readOnlyModel(new String[]{
                "ID", "Laboratory", "Equipment", "Problem", "Priority", "Status", "Date"});
        JTable table = createTable(model);
        int n = 0;
        for (Report r : reportList)
            if (r.reportedBy.equals(currentUser)) {
                model.addRow(new Object[]{r.id, r.laboratory, r.equipmentId, r.problem, r.priority, r.status, r.date});
                n++;
            }
        JButton edit = new JButton("EDIT REPORT");
        JButton cancel = new JButton("CANCEL REPORT");
        formatButton(edit);
        formatButton(cancel);
        edit.addActionListener(e -> {
            Report r = selectedReport(table, model);
            if (r == null) { JOptionPane.showMessageDialog(frame, "Select a report from the table first."); return; }
            if (showEditDialog(r)) openPage("My Reports");
        });
        cancel.addActionListener(e -> {
            Report r = selectedReport(table, model);
            if (r == null) { JOptionPane.showMessageDialog(frame, "Select a report from the table first."); return; }
            if (!r.status.equals(PENDING)) { JOptionPane.showMessageDialog(frame, "Only a Pending report can be cancelled."); return; }
            if (JOptionPane.showConfirmDialog(frame, "Cancel Report #" + r.id + " for " + r.equipmentId
                            + "? It will leave the repair queue.", "Cancel report",
                    JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) return;
            String error = cancelReport(r, currentUser, false);
            JOptionPane.showMessageDialog(frame, error != null ? error : "Report #" + r.id + " cancelled.");
            openPage("My Reports");
        });
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        actions.setOpaque(false);
        actions.add(edit);
        actions.add(cancel);

        JPanel section = section("My Reports", new JScrollPane(table), footerBar(new JLabel(viewText(n))));
        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setOpaque(false);
        content.add(section, BorderLayout.CENTER);
        content.add(actions, BorderLayout.SOUTH);
        return pageWrap("My Reports", "Reports you have submitted. A Pending report can be edited or cancelled.", content);
    }

    // All reports: filter by status, sort (merge sort on a copy), mark completed, undo, edit, delete.
    static JComponent adminReportsPage() {
        DefaultTableModel model = readOnlyModel(new String[]{
                "ID", "Laboratory", "Equipment", "Problem", "Priority", "Status", "Date"});
        JTable table = createTable(model);
        JTextArea details = new JTextArea(7, 30);
        details.setEditable(false);
        details.setLineWrap(true);
        details.setWrapStyleWord(true);
        details.setFont(new Font(FONT, Font.PLAIN, 13));
        details.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));

        JComboBox<String> filterBox = new JComboBox<>(new String[]{"All", PENDING, IN_PROGRESS, COMPLETED, CANCELLED});
        JComboBox<String> sortBox = new JComboBox<>(new String[]{"Report ID", "Equipment ID", "Priority", "Status", "Date"});
        JLabel count = new JLabel();
        JButton complete = new JButton("MARK COMPLETED");
        JButton edit = new JButton("EDIT REPORT");
        JButton delete = new JButton("DELETE REPORT");
        JButton undo = new JButton("UNDO LAST ACTION");
        JButton recent = new JButton("RECENT ACTIONS");
        formatButton(complete);
        formatButton(edit);
        formatButton(delete);
        formatButton(undo);
        formatButton(recent);
        delete.setBackground(DARK_RED);

        Runnable refresh = () -> {
            DynamicArray<Report> view = sortedReports(sortBox.getSelectedItem().toString());
            String filter = filterBox.getSelectedItem().toString();
            model.setRowCount(0);
            int n = 0;
            for (Report r : view) {
                if (filter.equals("All") || r.status.equals(filter)) {
                    model.addRow(new Object[]{r.id, r.laboratory, r.equipmentId, r.problem, r.priority, r.status, r.date});
                    n++;
                }
            }
            count.setText(viewText(n));
            details.setText(DETAIL_HINT);
            undo.setEnabled(!actionHistory.isEmpty());
        };
        refresh.run();
        filterBox.addActionListener(e -> refresh.run());
        sortBox.addActionListener(e -> refresh.run());

        table.getSelectionModel().addListSelectionListener(ev -> {
            if (ev.getValueIsAdjusting() || table.getSelectedRow() < 0) return;
            Report r = findReport(Integer.parseInt(model.getValueAt(table.getSelectedRow(), 0).toString()));
            if (r != null) details.setText(
                    "Report ID: #" + r.id + "\nLaboratory: " + r.laboratory + "\nEquipment ID: " + r.equipmentId
                            + "\nProblem: " + r.problem + "\nPriority: " + r.priority
                            + (r.priority.equals(r.basePriority) ? "" : " (aged from " + r.basePriority + ")")
                            + "\nReported By: " + r.reportedBy
                            + "\nDate: " + r.date + "\nStatus: " + r.status + "\n\nDescription: "
                            + (r.description.isEmpty() ? "(none)" : r.description));
        });

        JPanel filterBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        filterBar.setOpaque(false);
        filterBar.add(plainLabel("Status:"));
        filterBar.add(filterBox);
        filterBar.add(Box.createHorizontalStrut(14));
        filterBar.add(plainLabel("Sort by:"));
        filterBar.add(sortBox);

        JScrollPane tableScroll = new JScrollPane(table);
        tableScroll.setBorder(BorderFactory.createEmptyBorder());
        JScrollPane detailsScroll = new JScrollPane(details);
        detailsScroll.setBorder(BorderFactory.createTitledBorder("Selected Report Details"));
        detailsScroll.setPreferredSize(new Dimension(0, 170));
        JPanel body = new JPanel(new BorderLayout());
        body.setBackground(WHITE);
        body.add(tableScroll, BorderLayout.CENTER);
        body.add(detailsScroll, BorderLayout.SOUTH);
        JPanel section = section("Maintenance Reports", body, footerBar(count));

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        actions.setOpaque(false);
        actions.add(complete);
        actions.add(edit);
        actions.add(delete);
        actions.add(Box.createHorizontalStrut(20));
        actions.add(undo);
        actions.add(recent);

        complete.addActionListener(e -> {
            Report r = selectedReport(table, model);
            if (r == null) { JOptionPane.showMessageDialog(frame, "Select a report from the table first."); return; }
            String error = completeReport(r);
            if (error != null) { JOptionPane.showMessageDialog(frame, error); return; }
            JOptionPane.showMessageDialog(frame, "Report #" + r.id + " marked Completed.");
            refresh.run();
        });
        edit.addActionListener(e -> {
            Report r = selectedReport(table, model);
            if (r == null) { JOptionPane.showMessageDialog(frame, "Select a report from the table first."); return; }
            if (!r.status.equals(PENDING)) { JOptionPane.showMessageDialog(frame, "Only a Pending report can be edited."); return; }
            if (showEditDialog(r)) refresh.run();
        });
        delete.addActionListener(e -> {
            Report r = selectedReport(table, model);
            if (r == null) { JOptionPane.showMessageDialog(frame, "Select a report from the table first."); return; }
            if (JOptionPane.showConfirmDialog(frame, "Delete Report #" + r.id + " (" + r.equipmentId + ", "
                            + r.status + ") permanently?\nThis cannot be undone.", "Delete report",
                    JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) return;
            String error = deleteReport(r);
            JOptionPane.showMessageDialog(frame, error != null ? error : "Report #" + r.id + " deleted.");
            refresh.run();
        });
        undo.addActionListener(e -> {
            String problem = undoProblem();
            if (problem != null) { JOptionPane.showMessageDialog(frame, problem); return; }
            ActionRecord a = undoLastAction();
            if (a != null) JOptionPane.showMessageDialog(frame, "Undone: Report #" + a.reportId()
                    + " is back to " + a.oldStatus() + ".");
            refresh.run();
        });
        recent.addActionListener(e -> showRecentActionsDialog());

        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setOpaque(false);
        content.add(filterBar, BorderLayout.NORTH);
        content.add(section, BorderLayout.CENTER);
        content.add(actions, BorderLayout.SOUTH);
        return pageWrap("Maintenance Reports", "Admin / Office - View and manage submitted reports", content);
    }

    // Admin only: list the accounts, add a user, reset a password, delete a user.
    static JComponent userManagementPage() {
        DefaultTableModel model = readOnlyModel(new String[]{"Username", "Role"});
        JTable table = createTable(model);
        JLabel count = new JLabel();
        JButton add = new JButton("ADD USER");
        JButton reset = new JButton("RESET PASSWORD");
        JButton delete = new JButton("DELETE USER");
        formatButton(add);
        formatButton(reset);
        formatButton(delete);
        delete.setBackground(DARK_RED);

        Runnable refresh = () -> {
            model.setRowCount(0);
            for (Account a : accountList) model.addRow(new Object[]{a.username, a.role});
            count.setText(viewText(accountList.size()));
        };
        refresh.run();

        add.addActionListener(e -> { if (showNewAccountDialog(true)) refresh.run(); });
        reset.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { JOptionPane.showMessageDialog(frame, "Select a user from the table first."); return; }
            String name = model.getValueAt(row, 0).toString();
            String pw = askPassword("New password for \"" + name + "\" (at least 4 characters):");
            if (pw == null) return;
            String error = resetPassword(name, pw);
            JOptionPane.showMessageDialog(frame, error != null ? error : "Password for \"" + name + "\" was reset.");
        });
        delete.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) { JOptionPane.showMessageDialog(frame, "Select a user from the table first."); return; }
            String name = model.getValueAt(row, 0).toString();
            if (JOptionPane.showConfirmDialog(frame, "Delete the account \"" + name + "\"?\nTheir reports stay in the system.",
                    "Delete user", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) return;
            String error = deleteAccount(name, currentUser);
            if (error != null) JOptionPane.showMessageDialog(frame, error);
            refresh.run();
        });

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        actions.setOpaque(false);
        actions.add(add);
        actions.add(reset);
        actions.add(delete);

        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setOpaque(false);
        content.add(section("Accounts", new JScrollPane(table), footerBar(count)), BorderLayout.CENTER);
        content.add(actions, BorderLayout.SOUTH);
        return pageWrap("User Management", "Admin / Office - Add, reset and delete accounts", content);
    }

    // Equipment status: all PCs, filtered by laboratory and Working/Reported.
    static JComponent equipmentStatusPage() {
        JComboBox<String> labFilter = new JComboBox<>(new String[]{
                "All Laboratories", "IT Laboratory 1", "IT Laboratory 2", "IT Laboratory 3"});
        JComboBox<String> statusFilter = new JComboBox<>(new String[]{"All", "Working", "Reported"});
        JButton lookup = new JButton("HASH LOOKUP");
        formatButton(lookup);
        DefaultTableModel model = readOnlyModel(new String[]{"ID", "Laboratory", "Status"});
        JTable table = createTable(model);
        JLabel count = new JLabel();

        Runnable run = () -> {
            String lab = labFilter.getSelectedItem().toString();
            String st = statusFilter.getSelectedItem().toString();
            model.setRowCount(0);
            int n = 0;
            for (Equipment eq : equipmentList) {
                if ((lab.equals("All Laboratories") || eq.laboratory.equals(lab))
                        && (st.equals("All") || eq.status.equals(st))) {
                    String shown = eq.status;
                    int open = eq.openCount;
                    if (eq.status.equals("Reported") && open > 1) shown = "Reported (" + open + ")";
                    model.addRow(new Object[]{eq.id, eq.laboratory, shown});
                    n++;
                }
            }
            count.setText(viewText(n));
        };
        run.run();
        labFilter.addActionListener(e -> run.run());
        statusFilter.addActionListener(e -> run.run());
        lookup.addActionListener(e -> showPage("Equipment Status", lookupPage()));

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        bar.setOpaque(false);
        bar.add(plainLabel("Laboratory:"));
        bar.add(labFilter);
        bar.add(Box.createHorizontalStrut(14));
        bar.add(plainLabel("Status:"));
        bar.add(statusFilter);
        bar.add(Box.createHorizontalStrut(14));
        bar.add(lookup);

        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setOpaque(false);
        content.add(bar, BorderLayout.NORTH);
        content.add(section("Equipment", new JScrollPane(table), footerBar(count)), BorderLayout.CENTER);
        return pageWrap("Equipment Status", "Admin / Office - Filter computers by laboratory and status", content);
    }

    // Repair queue shown on the admin Home page: active reports, by arrival or by priority.
    // "By Priority" runs the active reports through a temporary PriorityRepairQueue (binary heap);
    // "TAKE NEXT REPAIR" removes the root of the real heap (highest-priority Pending report).
    static JPanel repairQueueSection() {
        DefaultTableModel model = readOnlyModel(new String[]{
                "#", "Report ID", "Equipment", "Laboratory", "Priority", "Status", "Problem"});
        JTable table = createTable(model);
        table.getColumnModel().getColumn(0).setMaxWidth(50);
        JLabel count = new JLabel();
        JComboBox<String> orderBox = new JComboBox<>(new String[]{"By Arrival", "By Priority"});
        JButton next = new JButton("TAKE NEXT REPAIR");
        formatButton(next);

        Runnable refresh = () -> {
            DynamicArray<Report> active = new DynamicArray<>();
            for (Report r : reportList) if (isOpen(r.status)) active.add(r);
            DynamicArray<Report> ordered;
            if (orderBox.getSelectedItem().equals("By Priority")) {
                PriorityRepairQueue pq = new PriorityRepairQueue();
                for (Report r : active) pq.enqueue(r);
                ordered = pq.displayOrder();
            } else {
                ordered = active;                                    // reportList is already in submission order
            }
            model.setRowCount(0);
            int position = 1;
            for (Report r : ordered)
                model.addRow(new Object[]{position++, r.id, r.equipmentId, r.laboratory, r.priority, r.status, r.problem});
            count.setText(ordered.isEmpty() ? "The repair queue is empty." : viewText(ordered.size()));
            next.setEnabled(!repairQueue.isEmpty());
        };
        refresh.run();
        orderBox.addActionListener(e -> refresh.run());
        next.addActionListener(e -> {
            Report r = takeNextRepair();
            if (r != null) JOptionPane.showMessageDialog(frame, "Report #" + r.id + " (" + r.equipmentId
                    + ", " + r.priority + ") is now In Progress.");
            openPage("Home");
        });

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        toolbar.setBackground(WHITE);
        toolbar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, GRID));
        toolbar.add(plainLabel("Order:"));
        toolbar.add(orderBox);
        toolbar.add(Box.createHorizontalStrut(14));
        toolbar.add(next);

        JPanel body = new JPanel(new BorderLayout());
        body.setBackground(WHITE);
        body.add(toolbar, BorderLayout.NORTH);
        body.add(new JScrollPane(table), BorderLayout.CENTER);
        return section("Repair Queue - Active Reports", body, footerBar(count));
    }

    static int countReportedEquipment() {
        int c = 0;
        for (Equipment eq : equipmentList) if (eq.status.equals("Reported")) c++;
        return c;
    }

    // Hash-table lookup: find a report or equipment by ID and show how the table found it.
    static JComponent lookupPage() {
        JComboBox<String> type = new JComboBox<>(new String[]{"Report ID", "Equipment ID"});
        JTextField field = new JTextField(12);
        field.setFont(new Font(FONT, Font.PLAIN, 14));
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_C), BorderFactory.createEmptyBorder(4, 8, 4, 8)));
        JButton lookup = new JButton("LOOK UP");
        JButton history = new JButton("VIEW EQUIPMENT HISTORY");
        formatButton(lookup);
        formatButton(history);
        history.setEnabled(false);
        JLabel info = plainLabel(" ");
        info.setFont(new Font(FONT, Font.BOLD, 13));
        info.setForeground(DARK_BLUE);

        DefaultTableModel model = readOnlyModel(new String[]{"ID", "Laboratory", "Equipment", "Problem", "Priority", "Status"});
        JTable table = createTable(model);
        JTextArea steps = new JTextArea(6, 40);
        steps.setEditable(false);
        steps.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        steps.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        steps.setText("Enter an ID to see how the hash table finds it.");
        JScrollPane stepsScroll = new JScrollPane(steps);
        stepsScroll.setBorder(BorderFactory.createTitledBorder("Hash table trace"));
        stepsScroll.setPreferredSize(new Dimension(0, 160));
        JLabel stats = new JLabel("Report table: " + reportIndex.size() + " entries, " + reportIndex.capacity()
                + " buckets, longest chain " + reportIndex.longestChain()
                + "   |   Equipment table: " + equipmentIndex.size() + " entries, "
                + equipmentIndex.capacity() + " buckets, longest chain " + equipmentIndex.longestChain());
        JPanel footer = footerBar(stats);

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        bar.setBackground(WHITE);
        bar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, GRID));
        bar.add(plainLabel("Look up by:"));
        bar.add(type);
        bar.add(field);
        bar.add(lookup);
        bar.add(history);
        JButton backBtn = new JButton("BACK");
        formatButton(backBtn);
        backBtn.addActionListener(e -> openPage("Equipment Status"));
        bar.add(backBtn);

        JPanel resultPane = new JPanel(new BorderLayout());
        resultPane.setBackground(WHITE);
        info.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        resultPane.add(info, BorderLayout.NORTH);
        resultPane.add(new JScrollPane(table), BorderLayout.CENTER);
        resultPane.add(stepsScroll, BorderLayout.SOUTH);

        JPanel body = new JPanel(new BorderLayout());
        body.setBackground(WHITE);
        body.add(bar, BorderLayout.NORTH);
        body.add(resultPane, BorderLayout.CENTER);

        final String[] found = {null};
        lookup.addActionListener(e -> {
            String key = field.getText().trim();
            if (key.isEmpty()) { JOptionPane.showMessageDialog(frame, "Enter an ID."); return; }
            model.setRowCount(0);
            history.setEnabled(false);
            found[0] = null;
            if (type.getSelectedIndex() == 0) {                       // Report ID
                int id;
                try { id = Integer.parseInt(key); }
                catch (NumberFormatException ex) { JOptionPane.showMessageDialog(frame, "Report ID must be a number."); return; }
                Report r = findReport(id);
                steps.setText(reportIndex.trace(String.valueOf(id)));
                if (r != null) {
                    model.addRow(new Object[]{r.id, r.laboratory, r.equipmentId, r.problem, r.priority, r.status});
                    info.setText("Report #" + r.id + " found.");
                } else info.setText("No report with ID " + id + ".");
            } else {                                                  // Equipment ID
                Equipment eq = findEquipment(key);
                steps.setText(equipmentIndex.trace(equipmentKey(key)));
                if (eq != null) {
                    info.setText(eq.id + " | " + eq.laboratory + " | " + eq.status + " | history entries: " + eq.history.size());
                    for (Report r : eq.history)
                        model.addRow(new Object[]{r.id, r.laboratory, r.equipmentId, r.problem, r.priority, r.status});
                    history.setEnabled(true);
                    found[0] = eq.id;
                } else info.setText("No equipment with ID " + key + ".");
            }
            steps.setCaretPosition(0);
        });
        field.addActionListener(e -> lookup.doClick());
        history.addActionListener(e -> { if (found[0] != null) showPage("Equipment Status", equipmentHistoryPage(found[0])); });

        return pageWrap("Hash Table Lookup", "Admin / Office - Find a report or equipment by ID",
                section("Lookup", body, footer));
    }

    static JComponent equipmentHistoryPage(String equipmentId) {
        Equipment eq = findEquipment(equipmentId);
        JTextArea area = new JTextArea();
        area.setEditable(false);
        area.setFont(new Font(FONT, Font.PLAIN, 13));
        area.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        int n = 0;
        if (eq == null || eq.history.isEmpty()) {
            area.setText("No maintenance history recorded for " + equipmentId + ".");
        } else {
            area.append("History for " + eq.id + " (" + eq.history.size() + " entries, oldest first):\n\n");
            for (Report r : eq.history) {
                area.append("#" + r.id + " | " + r.date + " | " + r.problem + " | " + r.priority + " | " + r.status + "\n");
                n++;
            }
        }
        JButton back = new JButton("BACK TO LOOKUP");
        formatButton(back);
        back.addActionListener(e -> showPage("Equipment Status", lookupPage()));
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        actions.setOpaque(false);
        actions.add(back);

        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setOpaque(false);
        content.add(section("Maintenance History - " + equipmentId, new JScrollPane(area), footerBar(new JLabel(viewText(n)))),
                BorderLayout.CENTER);
        content.add(actions, BorderLayout.SOUTH);
        return pageWrap("Maintenance History", "Linked-list history of one equipment, oldest first.", content);
    }

    // Recent actions: stack, most recent first (shown in a dialog from Maintenance Reports).
    static void showRecentActionsDialog() {
        JTextArea area = new JTextArea();
        area.setEditable(false);
        area.setFont(new Font(FONT, Font.PLAIN, 13));
        if (actionHistory.isEmpty()) area.setText("No administrative actions recorded this session.");
        else for (ActionRecord a : actionHistory.traverse()) area.append("- " + a.text() + "\n");
        area.setCaretPosition(0);
        JScrollPane sp = new JScrollPane(area);
        sp.setPreferredSize(new Dimension(640, 260));
        JOptionPane.showMessageDialog(frame, sp, "Recent Actions (most recent first)", JOptionPane.PLAIN_MESSAGE);
    }

    // ---------------------------------------------------------------------
    // UI BUILDING BLOCKS
    // ---------------------------------------------------------------------
    static DefaultTableModel readOnlyModel(String[] cols) {
        return new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
    }

    static String viewText(int n) { return n == 0 ? "No records to view" : "View 1 - " + n + " of " + n; }

    static JPanel pageWrap(String title, String subtitle, JComponent content) {
        JPanel page = new JPanel(new BorderLayout(0, 16));
        page.setBackground(PAGE_BG);
        page.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));
        JPanel head = new JPanel();
        head.setOpaque(false);
        head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
        JLabel t = new JLabel(title);
        t.setFont(new Font(FONT, Font.BOLD, 24));
        t.setForeground(DARK_BLUE);
        t.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel s = new JLabel(subtitle);
        s.setFont(new Font(FONT, Font.PLAIN, 13));
        s.setForeground(MUTED);
        s.setAlignmentX(Component.LEFT_ALIGNMENT);
        head.add(t);
        head.add(Box.createVerticalStrut(3));
        head.add(s);
        page.add(head, BorderLayout.NORTH);
        page.add(content, BorderLayout.CENTER);
        return page;
    }

    // Blue title bar + body + optional gray footer.
    static JPanel section(String title, JComponent body, JComponent footer) {
        JPanel outer = new JPanel(new BorderLayout());
        outer.setBackground(WHITE);
        outer.setBorder(BorderFactory.createLineBorder(BORDER_C));
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(BLUE);
        header.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        JLabel label = new JLabel(title);
        label.setFont(new Font(FONT, Font.PLAIN, 16));
        label.setForeground(WHITE);
        JLabel chevron = new JLabel("▲");
        chevron.setFont(new Font("Dialog", Font.PLAIN, 11));
        chevron.setForeground(WHITE);
        header.add(label, BorderLayout.WEST);
        header.add(chevron, BorderLayout.EAST);
        outer.add(header, BorderLayout.NORTH);
        outer.add(body, BorderLayout.CENTER);
        if (footer != null) outer.add(footer, BorderLayout.SOUTH);
        return outer;
    }

    static JPanel footerBar(JLabel countLabel) {
        JPanel footer = new JPanel(new BorderLayout());
        footer.setBackground(HEADER_BG);
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, GRID),
                BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        countLabel.setFont(new Font(FONT, Font.PLAIN, 12));
        countLabel.setForeground(TEXT);
        footer.add(countLabel, BorderLayout.EAST);
        return footer;
    }

    static JPanel statCard(String label, int value, Color accent) {
        JPanel card = new JPanel();
        card.setBackground(WHITE);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_C),
                BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 5, 0, 0, accent),
                        BorderFactory.createEmptyBorder(12, 14, 12, 14))));
        JLabel number = new JLabel(String.valueOf(value));
        number.setFont(new Font(FONT, Font.BOLD, 30));
        number.setForeground(accent);
        JLabel text = new JLabel(label);
        text.setFont(new Font(FONT, Font.PLAIN, 13));
        text.setForeground(MUTED);
        card.add(number);
        card.add(text);
        return card;
    }

    static JLabel plainLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(new Font(FONT, Font.PLAIN, 13));
        l.setForeground(TEXT);
        return l;
    }

    static void addFormRow(JPanel form, int row, String label, JComponent field, int height) {
        GridBagConstraints lc = new GridBagConstraints();
        lc.gridx = 0; lc.gridy = row; lc.anchor = GridBagConstraints.NORTHWEST;
        lc.insets = new Insets(8, 0, 8, 20);
        JLabel l = plainLabel(label);
        l.setPreferredSize(new Dimension(170, 32));
        form.add(l, lc);
        GridBagConstraints fc = new GridBagConstraints();
        fc.gridx = 1; fc.gridy = row; fc.anchor = GridBagConstraints.WEST;
        fc.insets = new Insets(8, 0, 8, 0);
        field.setPreferredSize(new Dimension(400, height));
        form.add(field, fc);
        if (row == 0) {                                   // push everything left
            GridBagConstraints pc = new GridBagConstraints();
            pc.gridx = 2; pc.gridy = 0; pc.weightx = 1;
            form.add(Box.createGlue(), pc);
        }
    }

    static void formatButton(JButton button) {
        button.setBackground(BLUE);
        button.setForeground(WHITE);
        button.setFont(new Font(FONT, Font.BOLD, 12));
        button.setOpaque(true);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setContentAreaFilled(true);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setBorder(BorderFactory.createEmptyBorder(8, 16, 8, 16));
        int textWidth = button.getFontMetrics(button.getFont()).stringWidth(button.getText());
        button.setPreferredSize(new Dimension(Math.max(textWidth + 48, 120), 38));
    }

    static void setScreen(JPanel p) { frame.setContentPane(p); frame.revalidate(); frame.repaint(); }

    // ---------------------------------------------------------------------
    // TABLE STYLING (gray header, striped rows, colored priority/status badges)
    // ---------------------------------------------------------------------
    static JTable createTable(DefaultTableModel model) {
        JTable t = new JTable(model);
        t.setRowHeight(32);
        t.setFont(new Font(FONT, Font.PLAIN, 13));
        t.setForeground(TEXT);
        t.setGridColor(GRID);
        t.setShowGrid(true);
        t.setIntercellSpacing(new Dimension(1, 1));
        t.setFillsViewportHeight(true);
        t.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        t.setSelectionBackground(new Color(204, 226, 247));
        t.setSelectionForeground(TEXT);
        JTableHeader h = t.getTableHeader();
        h.setReorderingAllowed(false);
        h.setPreferredSize(new Dimension(0, 36));
        h.setDefaultRenderer(new HeaderRenderer());
        CellRenderer renderer = new CellRenderer();
        for (int i = 0; i < t.getColumnCount(); i++) {
            TableColumn col = t.getColumnModel().getColumn(i);
            col.setCellRenderer(renderer);
            if (String.valueOf(col.getHeaderValue()).equals("ID")) col.setMaxWidth(80);
        }
        return t;
    }

    static Color[] badgeColors(String value) {
        switch (value) {
            case "High": return new Color[]{RED, WHITE};
            case "Medium": return new Color[]{AMBER, new Color(60, 45, 10)};
            case "Low": return new Color[]{new Color(130, 190, 60), WHITE};
            case "Pending": return new Color[]{AMBER, new Color(60, 45, 10)};
            case "In Progress": return new Color[]{BLUE, WHITE};
            case "Completed": return new Color[]{GREEN, WHITE};
            case "Cancelled": return new Color[]{GRAY, WHITE};
            case "Working": return new Color[]{GREEN, WHITE};
            case "Reported": return new Color[]{RED, WHITE};
            default:
                if (value.startsWith("Reported (")) return new Color[]{DARK_RED, WHITE};   // 2+ open reports
                return null;
        }
    }

    static class HeaderRenderer extends DefaultTableCellRenderer {
        HeaderRenderer() { setOpaque(true); setHorizontalAlignment(SwingConstants.LEFT); }
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                                                       boolean isSelected, boolean hasFocus, int row, int column) {
            super.getTableCellRendererComponent(table, value, false, false, row, column);
            setBackground(HEADER_BG);
            setForeground(TEXT);
            setFont(new Font(FONT, Font.BOLD, 13));
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 1, GRID),
                    BorderFactory.createEmptyBorder(0, 8, 0, 8)));
            return this;
        }
    }

    static class CellRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                                                       boolean isSelected, boolean hasFocus, int row, int column) {
            super.getTableCellRendererComponent(table, value, isSelected, false, row, column);
            setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
            setHorizontalAlignment(SwingConstants.LEFT);
            setFont(new Font(FONT, Font.PLAIN, 13));

            String colName = table.getColumnName(column);
            Color[] badge = null;
            if (colName.equals("Priority") || colName.equals("Status")) badge = badgeColors(String.valueOf(value));

            // Admin tables: highlight rows whose PC has two or more open reports.
            boolean multiIssue = false;
            if (isAdmin()) {
                try {
                    int eqCol = table.getColumnModel().getColumnIndex("Equipment");
                    Object eqId = table.getValueAt(row, eqCol);
                    multiIssue = eqId != null && countOpenReports(eqId.toString()) > 1;
                } catch (IllegalArgumentException ex) { /* no Equipment column */ }
            }

            if (badge != null) {
                setHorizontalAlignment(SwingConstants.CENTER);
                setBackground(badge[0]);
                setForeground(badge[1]);
            } else if (multiIssue && colName.equals("Equipment")) {
                setBackground(RED);
                setForeground(WHITE);
                setFont(new Font(FONT, Font.BOLD, 13));
            } else if (multiIssue && !isSelected) {
                setBackground(new Color(253, 227, 225));
                setForeground(TEXT);
            } else if (!isSelected) {
                setBackground(row % 2 == 0 ? WHITE : ROW_ALT);
                setForeground(TEXT);
            }
            return this;
        }
    }
}