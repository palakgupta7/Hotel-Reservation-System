import java.io.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * HotelBookingApp
 * - Console menu to search, book, cancel, and view bookings
 * - OOP design with Room, Booking, Hotel, PaymentProcessor
 * - File I/O persistence via Java serialization (rooms.dat, bookings.dat)
 *
 * How to compile:  javac HotelBookingApp.java
 * How to run:      java HotelBookingApp
 */
public class HotelBookingApp {
    // ===== Utilities =====
    static final Scanner SC = new Scanner(System.in);
    static final DateTimeFormatter DF = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    public static void main(String[] args) {
        DataStore store = new DataStore("rooms.dat", "bookings.dat");
        Hotel hotel = store.load();

        if (hotel.getRooms().isEmpty()) {
            // Seed some rooms by category if first run
            hotel.seedDefaultRooms();
            store.save(hotel);
        }

        System.out.println("=== Welcome to CozyStay Hotel ===");
        boolean running = true;
        while (running) {
            printMenu();
            String choice = SC.nextLine().trim();
            switch (choice) {
                case "1" -> searchAvailability(hotel);
                case "2" -> createReservation(hotel, store);
                case "3" -> cancelReservation(hotel, store);
                case "4" -> viewBookingDetails(hotel);
                case "5" -> listAllRooms(hotel);
                case "6" -> { store.save(hotel); running = false; }
                default -> System.out.println("Invalid option. Try again.");
            }
        }
        System.out.println("Goodbye!");
    }

    static void printMenu() {
        System.out.println("\nMenu:");
        System.out.println("1) Search availability");
        System.out.println("2) Book a room");
        System.out.println("3) Cancel a reservation");
        System.out.println("4) View booking details");
        System.out.println("5) List all rooms");
        System.out.println("6) Save & Exit");
        System.out.print("Choose: ");
    }

    // ===== Menu Actions =====
    static void searchAvailability(Hotel hotel) {
        Category category = askCategory();
        LocalDate in = askDate("Enter check-in date (yyyy-MM-dd): ");
        LocalDate out = askDate("Enter check-out date (yyyy-MM-dd): ");
        if (!validateRange(in, out)) return;

        List<Room> free = hotel.searchAvailableRooms(category, in, out);
        if (free.isEmpty()) {
            System.out.println("No rooms available for the selected category and dates.");
        } else {
            System.out.println("Available rooms:");
            for (Room r : free) {
                System.out.printf(" - Room %s | %s | ₹%.2f/night%n", r.getNumber(), r.getCategory(), r.getNightlyRate());
            }
        }
    }

    static void createReservation(Hotel hotel, DataStore store) {
        System.out.println("-- Create Reservation --");
        Category category = askCategory();
        LocalDate in = askDate("Enter check-in date (yyyy-MM-dd): ");
        LocalDate out = askDate("Enter check-out date (yyyy-MM-dd): ");
        if (!validateRange(in, out)) return;

        List<Room> free = hotel.searchAvailableRooms(category, in, out);
        if (free.isEmpty()) {
            System.out.println("No rooms available for the selected category and dates.");
            return;
        }

        System.out.println("Available rooms:");
        for (int i = 0; i < free.size(); i++) {
            Room r = free.get(i);
            System.out.printf("%d) Room %s | %s | ₹%.2f/night%n", i + 1, r.getNumber(), r.getCategory(), r.getNightlyRate());
        }
        System.out.print("Pick a room (number): ");
        int idx = safeInt() - 1;
        if (idx < 0 || idx >= free.size()) {
            System.out.println("Invalid selection.");
            return;
        }
        Room chosen = free.get(idx);

        System.out.print("Guest full name: ");
        String guestName = SC.nextLine().trim();

        long nights = in.until(out).getDays();
        double amount = nights * chosen.getNightlyRate();
        System.out.printf("Total amount for %d nights: ₹%.2f%n", nights, amount);

        // Payment simulation
        PaymentReceipt receipt = PaymentProcessor.charge(amount);
        if (!receipt.success()) {
            System.out.println("Payment failed. Please try again.");
            return;
        }
        System.out.println("Payment successful. Txn ID: " + receipt.transactionId());

        Booking booking = hotel.createBooking(chosen, guestName, in, out, amount, receipt.transactionId());
        store.save(hotel);
        System.out.println("Booking confirmed! Your Booking ID is: " + booking.getId());
    }

    static void cancelReservation(Hotel hotel, DataStore store) {
        System.out.print("Enter Booking ID to cancel: ");
        String id = SC.nextLine().trim();
        Optional<Booking> opt = hotel.findBooking(id);
        if (opt.isEmpty()) {
            System.out.println("Booking not found.");
            return;
        }
        Booking b = opt.get();
        if (b.getStatus() == BookingStatus.CANCELLED) {
            System.out.println("Booking is already cancelled.");
            return;
        }
        boolean ok = hotel.cancelBooking(id);
        if (ok) {
            // Optional: simulate refund rules (simple full refund here)
            System.out.println("Booking cancelled. Refund (simulated) initiated for ₹" + String.format("%.2f", b.getAmountPaid()));
            store.save(hotel);
        } else {
            System.out.println("Unable to cancel booking.");
        }
    }

    static void viewBookingDetails(Hotel hotel) {
        System.out.print("Enter Booking ID: ");
        String id = SC.nextLine().trim();
        Optional<Booking> opt = hotel.findBooking(id);
        if (opt.isEmpty()) {
            System.out.println("Booking not found.");
            return;
        }
        Booking b = opt.get();
        System.out.println("\n--- Booking Details ---");
        System.out.println("Booking ID   : " + b.getId());
        System.out.println("Guest Name   : " + b.getGuestName());
        System.out.println("Room Number  : " + b.getRoom().getNumber());
        System.out.println("Category     : " + b.getRoom().getCategory());
        System.out.println("Check-in     : " + b.getCheckIn().format(DF));
        System.out.println("Check-out    : " + b.getCheckOut().format(DF));
        System.out.println("Nights       : " + b.getNights());
        System.out.println("Amount Paid  : ₹" + String.format("%.2f", b.getAmountPaid()));
        System.out.println("Payment Txn  : " + b.getPaymentTxnId());
        System.out.println("Status       : " + b.getStatus());
        System.out.println("------------------------\n");
    }

    static void listAllRooms(Hotel hotel) {
        System.out.println("-- Rooms Inventory --");
        hotel.getRooms().stream()
                .sorted(Comparator.comparing(Room::getCategory).thenComparing(Room::getNumber))
                .forEach(r -> System.out.printf("Room %s | %-7s | ₹%.2f/night%n",
                        r.getNumber(), r.getCategory(), r.getNightlyRate()));
    }

    // ===== Input Helpers =====
    static Category askCategory() {
        System.out.println("Choose category: 1) STANDARD  2) DELUXE  3) SUITE");
        System.out.print("Enter 1/2/3: ");
        String c = SC.nextLine().trim();
        return switch (c) {
            case "1" -> Category.STANDARD;
            case "2" -> Category.DELUXE;
            case "3" -> Category.SUITE;
            default -> {
                System.out.println("Invalid category. Defaulting to STANDARD.");
                yield Category.STANDARD;
            }
        };
    }

    static LocalDate askDate(String prompt) {
        while (true) {
            System.out.print(prompt);
            String s = SC.nextLine().trim();
            try {
                return LocalDate.parse(s, DF);
            } catch (Exception e) {
                System.out.println("Invalid date format. Try again.");
            }
        }
    }

    static boolean validateRange(LocalDate in, LocalDate out) {
        if (!out.isAfter(in)) {
            System.out.println("Check-out must be after check-in.");
            return false;
        }
        if (in.isBefore(LocalDate.now())) {
            System.out.println("Check-in cannot be in the past.");
            return false;
        }
        return true;
    }

    static int safeInt() {
        try {
            return Integer.parseInt(SC.nextLine().trim());
        } catch (Exception e) {
            return -1;
        }
    }
}

/* ========================= DOMAIN & SERVICES ========================= */

enum Category {
    STANDARD, DELUXE, SUITE
}

enum BookingStatus {
    ACTIVE, CANCELLED
}

class Room implements Serializable {
    private final String number;       // e.g., "101"
    private final Category category;   // STANDARD/DELUXE/SUITE
    private final double nightlyRate;

    public Room(String number, Category category, double nightlyRate) {
        this.number = number;
        this.category = category;
        this.nightlyRate = nightlyRate;
    }

    public String getNumber() { return number; }
    public Category getCategory() { return category; }
    public double getNightlyRate() { return nightlyRate; }

    @Override
    public String toString() {
        return "Room{" + number + ", " + category + ", ₹" + nightlyRate + "}";
    }
}

class Booking implements Serializable {
    private final String id; // UUID
    private final Room room;
    private final String guestName;
    private final LocalDate checkIn;
    private final LocalDate checkOut;
    private BookingStatus status;
    private final double amountPaid;
    private final String paymentTxnId;

    public Booking(Room room, String guestName, LocalDate checkIn, LocalDate checkOut,
                   double amountPaid, String paymentTxnId) {
        this.id = UUID.randomUUID().toString();
        this.room = room;
        this.guestName = guestName;
        this.checkIn = checkIn;
        this.checkOut = checkOut;
        this.status = BookingStatus.ACTIVE;
        this.amountPaid = amountPaid;
        this.paymentTxnId = paymentTxnId;
    }

    public String getId() { return id; }
    public Room getRoom() { return room; }
    public String getGuestName() { return guestName; }
    public LocalDate getCheckIn() { return checkIn; }
    public LocalDate getCheckOut() { return checkOut; }
    public long getNights() { return checkIn.until(checkOut).getDays(); }
    public BookingStatus getStatus() { return status; }
    public double getAmountPaid() { return amountPaid; }
    public String getPaymentTxnId() { return paymentTxnId; }

    public void cancel() { this.status = BookingStatus.CANCELLED; }

    public boolean overlaps(LocalDate in, LocalDate out) {
        // Overlaps if (in < existingOut) && (out > existingIn)
        return in.isBefore(this.checkOut) && out.isAfter(this.checkIn);
    }
}

class Hotel implements Serializable {
    private final List<Room> rooms = new ArrayList<>();
    private final List<Booking> bookings = new ArrayList<>();

    public List<Room> getRooms() { return rooms; }
    public List<Booking> getBookings() { return bookings; }

    public void seedDefaultRooms() {
        // 5 rooms each category with sample pricing
        addRooms(Category.STANDARD, 5, 101, 3000.0);
        addRooms(Category.DELUXE,   5, 201, 5000.0);
        addRooms(Category.SUITE,    3, 301, 9000.0);
    }

    private void addRooms(Category cat, int count, int startNumber, double rate) {
        for (int i = 0; i < count; i++) {
            rooms.add(new Room(String.valueOf(startNumber + i), cat, rate));
        }
    }

    public List<Room> searchAvailableRooms(Category category, LocalDate in, LocalDate out) {
        List<Room> candidates = rooms.stream()
                .filter(r -> r.getCategory() == category)
                .toList();

        List<Room> unavailable = new ArrayList<>();
        for (Booking b : bookings) {
            if (b.getStatus() == BookingStatus.ACTIVE
                    && b.getRoom().getCategory() == category
                    && b.overlaps(in, out)) {
                unavailable.add(b.getRoom());
            }
        }

        List<Room> free = new ArrayList<>();
        for (Room r : candidates) {
            if (!unavailable.contains(r)) free.add(r);
        }
        return free;
    }

    public Booking createBooking(Room room, String guest, LocalDate in, LocalDate out,
                                 double amount, String txnId) {
        // Defensive: ensure availability before adding
        boolean available = searchAvailableRooms(room.getCategory(), in, out).stream()
                .anyMatch(r -> r.getNumber().equals(room.getNumber()));
        if (!available) throw new IllegalStateException("Room not available for given dates.");

        Booking b = new Booking(room, guest, in, out, amount, txnId);
        bookings.add(b);
        return b;
    }

    public Optional<Booking> findBooking(String id) {
        return bookings.stream().filter(b -> b.getId().equals(id)).findFirst();
    }

    public boolean cancelBooking(String id) {
        Optional<Booking> opt = findBooking(id);
        opt.ifPresent(Booking::cancel);
        return opt.isPresent();
    }
}

record PaymentReceipt(boolean success, String transactionId) implements Serializable {}

class PaymentProcessor {
    // Simulates payment processing; always succeeds but could add random failures
    public static PaymentReceipt charge(double amount) {
        if (amount <= 0) return new PaymentReceipt(false, null);
        String txn = "TXN-" + UUID.randomUUID();
        // You can inject random failures if desired:
        // if (new Random().nextInt(100) < 5) return new PaymentReceipt(false, null);
        return new PaymentReceipt(true, txn);
    }
}

/* ========================= PERSISTENCE ========================= */

class DataStore {
    private final String roomsFile;
    private final String bookingsFile;

    public DataStore(String roomsFile, String bookingsFile) {
        this.roomsFile = roomsFile;
        this.bookingsFile = bookingsFile;
    }

    public Hotel load() {
        Hotel hotel = new Hotel();
        // Try to load rooms
        List<Room> rooms = readList(roomsFile);
        if (rooms != null) hotel.getRooms().addAll(rooms);

        // Try to load bookings
        List<Booking> bookings = readList(bookingsFile);
        if (bookings != null) hotel.getBookings().addAll(bookings);

        return hotel;
    }

    public void save(Hotel hotel) {
        writeList(roomsFile, hotel.getRooms());
        writeList(bookingsFile, hotel.getBookings());
        System.out.println("(Data saved)");
    }

    @SuppressWarnings("unchecked")
    private <T> List<T> readList(String path) {
        File f = new File(path);
        if (!f.exists()) return null;
        try (ObjectInputStream ois = new ObjectInputStream(new FileInputStream(f))) {
            Object obj = ois.readObject();
            return (List<T>) obj;
        } catch (Exception e) {
            System.out.println("Warning: Failed to read " + path + " (" + e.getMessage() + ")");
            return null;
        }
    }

    private <T> void writeList(String path, List<T> list) {
        try (ObjectOutputStream oos = new ObjectOutputStream(new FileOutputStream(path))) {
            oos.writeObject(list);
        } catch (Exception e) {
            System.out.println("Error saving " + path + ": " + e.getMessage());
        }
    }
}
