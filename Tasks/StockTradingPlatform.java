import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class StockTradingPlatform {

    static class Stock {
        final String symbol;
        double price;

        public Stock(String symbol, double price) {
            this.symbol = symbol;
            this.price = price;
        }

        public void applyRandomMove(Random r) {
            

            double pct = (r.nextDouble() - 0.5) * 0.1;
            price = Math.max(0.01, price * (1 + pct));
        }

        @Override
        public String toString() {
            return String.format("%s: %.2f", symbol, price);
        }
    }

    static class Holding {
        final String symbol;
        int quantity;
        double avgPrice;

        public Holding(String symbol, int quantity, double avgPrice) {
            this.symbol = symbol;
            this.quantity = quantity;
            this.avgPrice = avgPrice;
        }
    }

    static class Transaction {
        final LocalDateTime time;
        final String symbol;
        final int quantity;
        final double price;
        final String type;

        public Transaction(LocalDateTime time, String symbol, int quantity, double price, String type) {
            this.time = time;
            this.symbol = symbol;
            this.quantity = quantity;
            this.price = price;
            this.type = type;
        }

        public String toCsv() {
            return String.join(",",
                    time.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                    symbol,
                    String.valueOf(quantity),
                    String.format(Locale.ROOT, "%.2f", price),
                    type);
        }

        public static String csvHeader() { return "time,symbol,quantity,price,type"; }
    }

    static class Portfolio {
        double cash;
        Map<String, Holding> holdings = new HashMap<>();
        List<Transaction> history = new ArrayList<>();

        public Portfolio(double startingCash) {
            this.cash = startingCash;
        }

        public void buy(String symbol, int qty, double price) throws IllegalArgumentException {
            double cost = qty * price;
            if (qty <= 0) throw new IllegalArgumentException("Quantity must be positive");
            if (cost > cash) throw new IllegalArgumentException("Not enough cash");
            Holding h = holdings.get(symbol);
            if (h == null) {
                holdings.put(symbol, new Holding(symbol, qty, price));
            } else {
                double newTotal = h.avgPrice * h.quantity + price * qty;
                int newQty = h.quantity + qty;
                h.avgPrice = newTotal / newQty;
                h.quantity = newQty;
            }
            cash -= cost;
            history.add(new Transaction(LocalDateTime.now(), symbol, qty, price, "BUY"));
        }

        public void sell(String symbol, int qty, double price) throws IllegalArgumentException {
            Holding h = holdings.get(symbol);
            if (h == null || h.quantity < qty) throw new IllegalArgumentException("Not enough shares to sell");
            if (qty <= 0) throw new IllegalArgumentException("Quantity must be positive");
            h.quantity -= qty;
            if (h.quantity == 0) holdings.remove(symbol);
            double proceeds = qty * price;
            cash += proceeds;
            history.add(new Transaction(LocalDateTime.now(), symbol, -qty, price, "SELL"));
        }

        public double marketValue(Map<String, Stock> market) {
            double mv = cash;
            for (Holding h : holdings.values()) {
                Stock s = market.get(h.symbol);
                double p = (s != null) ? s.price : h.avgPrice;
                mv += h.quantity * p;
            }
            return mv;
        }

        public void saveToCsv(Path portfolioPath, Path txPath) throws IOException {

            try (BufferedWriter w = Files.newBufferedWriter(portfolioPath)) {
                w.write("symbol,quantity,avgPrice\n");
                for (Holding h : holdings.values()) {
                    w.write(String.join(",", h.symbol, String.valueOf(h.quantity), String.format(Locale.ROOT, "%.2f", h.avgPrice)));
                    w.write("\n");
                }
                w.write(String.join(",", "CASH", String.format(Locale.ROOT, "%.2f", cash)));
                w.write("\n");
            }
            try (BufferedWriter w = Files.newBufferedWriter(txPath)) {
                w.write(Transaction.csvHeader());
                w.write("\n");
                for (Transaction t : history) {
                    w.write(t.toCsv());
                    w.write("\n");
                }
            }
        }

        public void loadFromCsv(Path portfolioPath, Path txPath) throws IOException {
            holdings.clear();
            history.clear();
            if (Files.exists(portfolioPath)) {
                List<String> lines = Files.readAllLines(portfolioPath);
                for (String line : lines) {
                    if (line.strip().isEmpty() || line.startsWith("symbol")) continue;
                    String[] parts = line.split(",");
                    if (parts[0].equals("CASH")) {
                        cash = Double.parseDouble(parts[1]);
                    } else {
                        holdings.put(parts[0], new Holding(parts[0], Integer.parseInt(parts[1]), Double.parseDouble(parts[2])));
                    }
                }
            }
            if (Files.exists(txPath)) {
                List<String> lines = Files.readAllLines(txPath);
                for (String line : lines) {
                    if (line.strip().isEmpty() || line.startsWith("time")) continue;
                    String[] p = line.split(",");
                    history.add(new Transaction(LocalDateTime.parse(p[0]), p[1], Integer.parseInt(p[2]), Double.parseDouble(p[3]), p[4]));
                }
            }
        }
    }


    static class Market {
        final Map<String, Stock> stocks = new HashMap<>();
        final Random r = new Random();

        public Market(){
            stocks.put("AAPL", new Stock("AAPL", 170.00));
            stocks.put("MSFT", new Stock("MSFT", 330.00));
            stocks.put("GOOG", new Stock("GOOG", 140.00));
            stocks.put("AMZN", new Stock("AMZN", 150.00));
            stocks.put("TSLA", new Stock("TSLA", 250.00));
        }

        public void step() {
            for (Stock s : stocks.values()) s.applyRandomMove(r);
        }
    }


    public static void main(String[] args) throws Exception {
        Scanner sc = new Scanner(System.in);
        Market market = new Market();
        Portfolio portfolio = new Portfolio(10000.00);


        Path portfolioFile = Paths.get("portfolio.csv");
        Path txFile = Paths.get("transactions.csv");
        
        try { portfolio.loadFromCsv(portfolioFile, txFile); System.out.println("Loaded portfolio from files."); } catch (Exception e) { }

        System.out.println("Welcome to the simple Stock Trading Platform (console)");
        printHelp();

        boolean running = true;
        long ticks = 0;
        while (running) {
            
            market.step();
            ticks++;

            System.out.printf("\n[%s] Market snapshot (tick %d):\n", LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")), ticks);
            market.stocks.values().forEach(s -> System.out.println("  " + s));
            System.out.printf("Portfolio cash: %.2f, Market value total: %.2f\n", portfolio.cash, portfolio.marketValue(market.stocks));

            System.out.print("Enter command (help for cmds): ");
            String line = sc.nextLine().trim();
            if (line.isEmpty()) continue;
            String[] parts = line.split("\\s+");
            String cmd = parts[0].toLowerCase(Locale.ROOT);
            try {
                switch (cmd) {
                    case "help": printHelp(); break;
                    case "buy":
                        
                        if (parts.length < 3) { System.out.println("Usage: buy SYMBOL QTY"); break; }
                        String sym = parts[1].toUpperCase(Locale.ROOT);
                        int qty = Integer.parseInt(parts[2]);
                        Stock s = market.stocks.get(sym);
                        if (s == null) { System.out.println("Unknown symbol"); break; }
                        portfolio.buy(sym, qty, s.price);
                        System.out.printf("Bought %d %s at %.2f\n", qty, sym, s.price);
                        break;
                    case "sell":
                        if (parts.length < 3) { System.out.println("Usage: sell SYMBOL QTY"); break; }
                        sym = parts[1].toUpperCase(Locale.ROOT);
                        qty = Integer.parseInt(parts[2]);
                        s = market.stocks.get(sym);
                        if (s == null) { System.out.println("Unknown symbol"); break; }
                        portfolio.sell(sym, qty, s.price);
                        System.out.printf("Sold %d %s at %.2f\n", qty, sym, s.price);
                        break;
                    case "portfolio":
                        System.out.println("Holdings:");
                        if (portfolio.holdings.isEmpty()) System.out.println("  (none)");
                        for (Holding h : portfolio.holdings.values()) {
                            Stock st = market.stocks.get(h.symbol);
                            double mprice = st != null ? st.price : h.avgPrice;
                            System.out.printf("  %s  qty=%d avg=%.2f market=%.2f value=%.2f\n", h.symbol, h.quantity, h.avgPrice, mprice, h.quantity * mprice);
                        }
                        System.out.printf("Cash: %.2f\n", portfolio.cash);
                        System.out.printf("Total market value: %.2f\n", portfolio.marketValue(market.stocks));
                        break;
                    case "history":
                        System.out.println("Transactions:");
                        if (portfolio.history.isEmpty()) System.out.println("  (none)");
                        for (Transaction t : portfolio.history) System.out.printf("  %s %s %d @ %.2f\n", t.time.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME), t.type, t.quantity, t.price);
                        break;
                    case "save":
                        portfolio.saveToCsv(portfolioFile, txFile);
                        System.out.println("Saved portfolio and transactions to CSV files.");
                        break;
                    case "quit": case "exit":
                        portfolio.saveToCsv(portfolioFile, txFile);
                        System.out.println("Saved and exiting. Goodbye!");
                        running = false; break;
                    default:
                        System.out.println("Unknown command. Type 'help'");
                }
            } catch (Exception ex) {
                System.out.println("Error: " + ex.getMessage());
            }

            
            try { Thread.sleep(500); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
        }

        sc.close();
    }

    private static void printHelp() {
        System.out.println("Commands:");
        System.out.println("  buy SYMBOL QTY      - buy shares at current market price");
        System.out.println("  sell SYMBOL QTY     - sell shares at current market price");
        System.out.println("  portfolio           - show current holdings and values");
        System.out.println("  history             - show transaction history");
        System.out.println("  save                - persist portfolio and history to CSV");
        System.out.println("  help                - show this help");
        System.out.println("  quit / exit         - save and exit");
    }
}
