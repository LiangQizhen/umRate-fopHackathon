package umrate;

import java.time.LocalDate;
import java.util.Scanner;

import umrate.ai.AIService;
import umrate.exception.AISummaryUnavailableException;
import umrate.exception.InvalidInputException;
import umrate.exception.ReviewNotFoundException;
import umrate.exception.UMRateException;
import umrate.manager.ItemManager;
import umrate.manager.ReviewManager;
import umrate.manager.SuggestionManager;
import umrate.manager.UserManager;
import umrate.model.Course;
import umrate.model.RateableItem;
import umrate.model.Review;
import umrate.model.Suggestion;
import umrate.model.User;
import umrate.storage.FileHandler;

/**
 * Console entry point for the hackathon requirement: a Java text menu using Scanner,
 * running next to the web GUI (Main starts the web server and is used by Railway).
 * The menu only reads input and prints results: every business rule, exception and
 * file save is done by the existing managers, AIService and FileHandler, exactly as
 * the web server calls them. It uses the same data/ files, so DO NOT run the console
 * and the web server at the same time against the same files (last save wins).
 * Run from the project root: java -cp out umrate.ConsoleMain
 */
public class ConsoleMain {

    private final Scanner in = new Scanner(System.in);
    private final UserManager users;
    private final ItemManager items;
    private final ReviewManager reviews;
    private final SuggestionManager suggestions;
    private final FileHandler files;
    private final AIService ai;
    private final String currentSemester;

    /** The signed-in user, or null for a guest. */
    private User currentUser = null;
    private boolean running = true;

    public ConsoleMain(UserManager users, ItemManager items, ReviewManager reviews,
                       SuggestionManager suggestions, FileHandler files, AIService ai,
                       String currentSemester) {
        this.users = users;
        this.items = items;
        this.reviews = reviews;
        this.suggestions = suggestions;
        this.files = files;
        this.ai = ai;
        this.currentSemester = currentSemester;
    }

    public static void main(String[] args) {
        FileHandler files = new FileHandler();
        UserManager users = new UserManager();
        ItemManager items = new ItemManager();
        ReviewManager reviews = new ReviewManager();
        SuggestionManager suggestions = new SuggestionManager();

        try {
            files.loadUsers(users);
            files.loadItems(items);
            files.loadDetails(items);
            files.loadReviews(reviews);
            files.loadVotes(reviews);
            files.loadReports(reviews);
            files.loadSuggestions(suggestions);
            String semester = files.loadConfig("currentSemester", "2026/2027-S1");

            AIService ai = new AIService(System.getenv("ILMU_API_KEY"));
            ConsoleMain console = new ConsoleMain(
                    users, items, reviews, suggestions, files, ai, semester);
            console.run();
        } catch (Exception e) {
            System.out.println("UM-Rate could not start: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // Menu loop
    // ------------------------------------------------------------------

    private void run() {
        System.out.println("=== UM-Rate console (AI " + (ai.isOnline() ? "online" : "offline fallback")
                + ", semester " + currentSemester + ") ===");

        while (running) {
            if (currentUser == null) {
                guestMenu();
            } else if (currentUser.canManage()) {
                adminMenu();
            } else {
                studentMenu();
            }
        }
        System.out.println("Goodbye!");
    }

    /** Prints the role's menu and dispatches; 0 always means back / exit. */
    private void guestMenu() {
        System.out.println();
        System.out.println("--- Guest menu ---");
        System.out.println("1. Browse items by category");
        System.out.println("2. Search items and reviews");
        System.out.println("3. View an item's reviews and AI summary");
        System.out.println("4. Login");
        System.out.println("5. Register (student)");
        System.out.println("0. Exit");
        int choice = readInt("Choose: ");
        switch (choice) {
            case 1: browseItems(null); break;
            case 2: searchItems(null); break;
            case 3: viewItem(null); break;
            case 4: login(); break;
            case 5: register(); break;
            case 0: running = false; break;
            default: System.out.println("Invalid choice."); break;
        }
    }

    private void studentMenu() {
        System.out.println();
        System.out.println("--- Student menu (" + currentUser.getName() + ") ---");
        System.out.println("1. Browse items by category");
        System.out.println("2. Search items and reviews");
        System.out.println("3. View an item's reviews and AI summary");
        System.out.println("4. Rate an item (write a review)");
        System.out.println("5. Edit my review");
        System.out.println("6. Delete my review");
        System.out.println("7. Mark a review as Helpful");
        System.out.println("8. Report a review");
        System.out.println("9. Suggest a new listing");
        System.out.println("10. My reviews");
        System.out.println("11. My suggestions");
        System.out.println("12. View student parties");
        System.out.println("0. Logout / exit");
        int choice = readInt("Choose: ");
        switch (choice) {
            case 1: browseItems(currentUser); break;
            case 2: searchItems(currentUser); break;
            case 3: viewItem(currentUser); break;
            case 4: rateItem(); break;
            case 5: editReview(); break;
            case 6: deleteReview(); break;
            case 7: voteHelpful(true); break;
            case 8: reportReview(); break;
            case 9: suggestItem(); break;
            case 10: listMyReviews(); break;
            case 11: listMySuggestions(); break;
            case 12: browseParties(); break;
            case 0: currentUser = null; break;
            default: System.out.println("Invalid choice."); break;
        }
    }

    private void adminMenu() {
        System.out.println();
        System.out.println("--- Admin menu (" + currentUser.getName() + ") ---");
        System.out.println("1. Browse items by category");
        System.out.println("2. Search items and reviews");
        System.out.println("3. View an item's reviews and AI summary");
        System.out.println("4. Add a listing");
        System.out.println("5. Rename a listing");
        System.out.println("6. Delete a listing");
        System.out.println("7. Moderation desk (flagged and reported reviews)");
        System.out.println("8. Handle waiting suggestions");
        System.out.println("9. Delete any review");
        System.out.println("0. Logout / exit");
        int choice = readInt("Choose: ");
        switch (choice) {
            case 1: browseItems(currentUser); break;
            case 2: searchItems(currentUser); break;
            case 3: viewItem(currentUser); break;
            case 4: addListing(); break;
            case 5: renameListing(); break;
            case 6: deleteListing(); break;
            case 7: moderationDesk(); break;
            case 8: handleSuggestions(); break;
            case 9: deleteReview(); break;
            case 0: currentUser = null; break;
            default: System.out.println("Invalid choice."); break;
        }
    }

    // ------------------------------------------------------------------
    // Shared read helpers (input validation lives only here, in the UI layer)
    // ------------------------------------------------------------------

    private int readInt(String label) {
        while (true) {
            System.out.print(label);
            String line = in.hasNextLine() ? in.nextLine().trim() : "";
            try {
                return Integer.parseInt(line);
            } catch (NumberFormatException e) {
                System.out.println("Please type a number.");
            }
        }
    }

    private String readLine(String label) {
        System.out.print(label);
        return in.nextLine().trim();
    }

    private int readScore(String label) {
        while (true) {
            int value = readInt(label + " (1-5): ");
            if (value >= 1 && value <= 5) {
                return value;
            }
            System.out.println("The score must be 1 to 5.");
        }
    }

    /** Runs one manager action and turns every business exception into a friendly line. */
    private void tryAction(String task, Action action) {
        try {
            action.run();
        } catch (UMRateException | IllegalArgumentException e) {
            System.out.println(task + " failed: " + e.getMessage());
        } catch (Exception e) {
            System.out.println(task + " failed unexpectedly: " + e.getMessage());
        }
    }

    private interface Action {
        void run() throws Exception;
    }

    // ------------------------------------------------------------------
    // Guest / shared features
    // ------------------------------------------------------------------

    private void browseItems(User viewer) {
        System.out.println("Categories: 1=COURSE 2=CAFE 3=STUDYSPOT 4=PARTY 5=ALL");
        int pick = readInt("Choose: ");
        String category = pick == 1 ? "COURSE" : pick == 2 ? "CAFE"
                : pick == 3 ? "STUDYSPOT" : pick == 4 ? "PARTY" : null;

        tryAction("Browsing", () -> {
            RateableItem[] list;
            if (category == null) {
                list = new RateableItem[items.getItemCount()];
                System.arraycopy(items.getItems(), 0, list, 0, list.length);
            } else {
                if ("PARTY".equals(category) && viewer == null) {
                    throw new InvalidInputException("Login to view student parties");
                }
                list = items.listByCategory(category);
            }
            items.sortByRating(list, reviews);
            printItems(list, viewer);
        });
    }

    /** Parties are only shown after login (R16). */
    private void browseParties() {
        RateableItem[] list = items.listByCategory("PARTY");
        items.sortByRating(list, reviews);
        printItems(list, currentUser);
    }

    private void printItems(RateableItem[] list, User viewer) {
        if (list.length == 0) {
            System.out.println("(no items)");
            return;
        }
        for (int i = 0; i < list.length; i++) {
            RateableItem item = list[i];
            boolean locked = viewer == null && "PARTY".equals(item.getCategory());
            String score = locked ? "locked (login to see party ratings)"
                    : "avg " + String.format("%.2f", reviews.overallAverage(item))
                      + " (" + reviews.reviewsForItem(item.getId(), true).length + " reviews)";
            System.out.println(" " + item.getId() + "  " + item.getName() + "  [" + item.getCategory() + "]  " + score);
        }
    }

    private void searchItems(User viewer) {
        String query = readLine("Search for: ");
        if (query.isEmpty()) {
            System.out.println("Type something to search for.");
            return;
        }
        RateableItem[] found = items.search(query);
        Review[] foundReviews = reviews.searchReviews(query, found);
        if (viewer == null) {
            // Guests must not see party listings or party reviews in search results (R16).
            int before = foundReviews.length;
            found = withoutParties(found);
            foundReviews = withoutPartyReviews(foundReviews);
            if (found.length + foundReviews.length < before) {
                System.out.println("(some party results are hidden: login to see them)");
            }
        }
        items.sortByRating(found, reviews);
        printItems(found, viewer);
        if (foundReviews.length > 0) {
            System.out.println("Matching reviews:");
            printReviews(foundReviews, viewer);
        }
    }

    private void viewItem(User viewer) {
        String id = readLine("Item ID (e.g. C001): ").toUpperCase();
        tryAction("Looking up " + id, () -> {
            RateableItem item = items.findById(id);
            if ("PARTY".equals(item.getCategory()) && viewer == null) {
                throw new InvalidInputException("Login to view student parties");
            }
            System.out.println(item.getName() + " [" + item.getCategory() + "]");
            String[] criteria = item.getCriteria();
            double[] averages = reviews.criteriaAverages(item);
            for (int i = 0; i < criteria.length; i++) {
                System.out.println("  " + criteria[i] + ": "
                        + String.format("%.2f", averages[i]) + " / 5");
            }
            System.out.println("  Overall: " + String.format("%.2f", reviews.overallAverage(item))
                    + " / 5, distribution 5..1 stars: " + join(reviews.distribution(item)));

            for (int f = 0; f < item.getFactCount(); f++) {
                System.out.println("  " + item.getFactKeys()[f] + ": " + item.getFactValues()[f]);
            }

            Review[] list = reviews.reviewsForItem(id, true);
            System.out.println("Visible reviews: " + list.length);
            printReviews(list, viewer);

            if (list.length < 3) {
                System.out.println("(AI summary needs at least 3 visible reviews)");
                return;
            }
            String[] summary = files.loadSummary(id, list.length);
            if (summary == null) {
                summary = ai.summarise(item, averages, list);
                if (summary == null) {
                    System.out.println("AI summary unavailable, please try again later.");
                    return;
                }
                files.saveSummary(id, list.length, summary);
            }
            System.out.println("--- AI summary ---");
            System.out.println("Pros:    " + summary[0]);
            System.out.println("Cons:    " + summary[1]);
            System.out.println("Verdict: " + summary[2]);
        });
    }

    private void printReviews(Review[] list, User viewer) {
        for (int i = 0; i < list.length; i++) {
            Review review = list[i];
            RateableItem item = null;
            try {
                item = items.findById(review.getItemId());
            } catch (UMRateException e) {
                // item was deleted; show the review without a name
            }
            String reviewerName = review.getMatricNo();
            User author = users.findByMatric(review.getMatricNo());
            if (author != null) {
                reviewerName = author.getName();
            }
            if (item != null) {
                reviewerName = item.getReviewerDisplayName(reviewerName);
            }
            boolean mine = viewer != null
                    && viewer.getMatricNo().equalsIgnoreCase(review.getMatricNo());

            System.out.println("  " + review.getId() + "  by " + reviewerName
                    + (mine ? " (you)" : "")
                    + "  " + review.getDate()
                    + "  overall " + String.format("%.1f",
                            item == null ? 0.0 : item.calculateOverallScore(review.getScores()))
                    + "  helpful " + reviews.helpfulCount(review.getId())
                    + "  [" + review.getStatus() + "]");
            System.out.println("    " + review.getComment());
        }
    }

    private static RateableItem[] withoutParties(RateableItem[] source) {
        int count = 0;
        for (RateableItem item : source) {
            if (item != null && !"PARTY".equals(item.getCategory())) {
                count++;
            }
        }
        RateableItem[] result = new RateableItem[count];
        int index = 0;
        for (RateableItem item : source) {
            if (item != null && !"PARTY".equals(item.getCategory())) {
                result[index++] = item;
            }
        }
        return result;
    }

    private Review[] withoutPartyReviews(Review[] list) {
        int count = 0;
        for (int i = 0; i < list.length; i++) {
            if (!isPartyReview(list[i])) {
                count++;
            }
        }
        Review[] result = new Review[count];
        int out = 0;
        for (int i = 0; i < list.length; i++) {
            if (!isPartyReview(list[i])) {
                result[out++] = list[i];
            }
        }
        return result;
    }

    private boolean isPartyReview(Review review) {
        try {
            return "PARTY".equals(items.findById(review.getItemId()).getCategory());
        } catch (UMRateException e) {
            return false;
        }
    }

    private static String join(int[] values) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(values[i]);
        }
        return sb.append(']').toString();
    }

    // ------------------------------------------------------------------
    // Accounts
    // ------------------------------------------------------------------

    private void login() {
        String matricNo = readLine("Matric no. (8 digits): ");
        String password = readLine("Password: ");
        tryAction("Login", () -> {
            if (!UserManager.isValidMatric(matricNo)) {
                throw new InvalidInputException("The matric number must be exactly 8 digits");
            }
            User user = users.login(matricNo, password);
            currentUser = user;
            System.out.println("Welcome, " + user.getName() + " (" + user.getRole() + ")");
        });
    }

    private void register() {
        String matricNo = readLine("Matric no. (8 digits): ");
        String name = readLine("Name: ");
        String password = readLine("Password (min 8 characters): ");
        // The console has no email step: the web sign-up page owns the Siswamail code flow.
        tryAction("Register", () -> {
            UserManager.checkNewAccount(name, password);
            User created = users.register(matricNo, name, password);
            files.saveUsers(users);
            System.out.println("Account created for " + created.getName()
                    + ". (Email verification happens on the web sign-up page.)");
        });
    }

    // ------------------------------------------------------------------
    // Student features (all rules live in the managers)
    // ------------------------------------------------------------------

    private void rateItem() {
        String itemId = readLine("Item ID to rate (e.g. F001): ").toUpperCase();
        tryAction("Rating", () -> {
            RateableItem item = items.findById(itemId);
            String[] criteria = item.getCriteria();
            int[] scores = new int[4];
            System.out.println("Rate " + item.getName() + " [" + item.getCategory() + "]");
            for (int i = 0; i < criteria.length; i++) {
                scores[i] = readScore(criteria[i]);
            }
            String comment = readLine("Comment (10-500 characters): ");
            // No photo support in the console: the web form owns photo uploads.
            Review review = reviews.addReview(currentUser, item, scores, comment,
                    null, currentSemester, ai);
            files.saveReviews(reviews);
            System.out.println("Review saved as " + review.getId() + " with status " + review.getStatus());
        });
    }

    private void editReview() {
        String reviewId = readLine("Review ID to edit (e.g. R0001): ").toUpperCase();
        Review[] mine = reviews.reviewsByUser(currentUser.getMatricNo());
        Review found = null;
        for (int i = 0; i < mine.length; i++) {
            if (mine[i].getId().equals(reviewId)) {
                found = mine[i];
                break;
            }
        }
        if (found == null) {
            System.out.println("You have no review with that ID. Your reviews:");
            printReviews(mine, currentUser);
            return;
        }
        final Review target = found;
        tryAction("Editing " + reviewId, () -> {
            RateableItem item = items.findById(target.getItemId());
            String[] criteria = item.getCriteria();
            int[] scores = new int[4];
            System.out.println("New scores for " + item.getName());
            for (int i = 0; i < criteria.length; i++) {
                scores[i] = readScore(criteria[i]);
            }
            String comment = readLine("New comment (10-500 characters): ");
            reviews.editReview(currentUser, reviewId, scores, comment, ai);
            files.saveReviews(reviews);
            System.out.println("Review updated.");
        });
    }

    private void deleteReview() {
        String reviewId = readLine("Review ID to delete (e.g. R0001): ").toUpperCase();
        tryAction("Deleting " + reviewId, () -> {
            reviews.deleteReview(currentUser, reviewId);
            files.saveReviews(reviews);
            files.saveVotes(reviews);
            files.saveReports(reviews);
            System.out.println("Review deleted.");
        });
    }

    private void voteHelpful(boolean add) {
        String reviewId = readLine("Review ID (e.g. R0001): ").toUpperCase();
        tryAction("Marking helpful", () -> {
            reviews.addVote(reviewId, currentUser.getMatricNo());
            files.saveVotes(reviews);
            System.out.println("Marked helpful. Count: " + reviews.helpfulCount(reviewId));
        });
    }

    private void unvoteHelpful() {
        String reviewId = readLine("Review ID (e.g. R0001): ").toUpperCase();
        tryAction("Removing helpful vote", () -> {
            reviews.removeVote(reviewId, currentUser.getMatricNo());
            files.saveVotes(reviews);
            System.out.println("Vote removed. Count: " + reviews.helpfulCount(reviewId));
        });
    }

    private void reportReview() {
        String reviewId = readLine("Review ID to report (e.g. R0001): ").toUpperCase();
        String reason = readLine("Reason: ");
        tryAction("Reporting", () -> {
            reviews.addReport(reviewId, currentUser.getMatricNo(), reason);
            files.saveReports(reviews);
            System.out.println("Reported. An admin will look at it.");
        });
    }

    private void suggestItem() {
        System.out.println("Category: 1=COURSE 2=CAFE 3=STUDYSPOT");
        int pick = readInt("Choose: ");
        String category = pick == 1 ? "COURSE" : pick == 2 ? "CAFE" : "STUDYSPOT";
        String name = readLine("Listing name: ");
        String details = readLine("Details (optional): ");
        tryAction("Suggesting", () -> {
            Suggestion created = suggestions.addSuggestion(currentUser, category, name,
                    details, LocalDate.now().toString(), items);
            files.saveSuggestions(suggestions);
            System.out.println("Suggestion " + created.getId() + " saved ("
                    + created.getSupporterCount() + " supporters).");
        });
    }

    private void listMyReviews() {
        printReviews(reviews.reviewsByUser(currentUser.getMatricNo()), currentUser);
    }

    private void listMySuggestions() {
        Suggestion[] mine = suggestions.listByStudent(currentUser.getMatricNo());
        if (mine.length == 0) {
            System.out.println("(no suggestions yet)");
            return;
        }
        for (int i = 0; i < mine.length; i++) {
            Suggestion s = mine[i];
            System.out.println("  " + s.getId() + "  [" + s.getCategory() + "] " + s.getName()
                    + "  " + s.getStatus() + "  supporters: " + s.getSupporterCount()
                    + (s.getReason().isEmpty() ? "" : "  reason: " + s.getReason()));
        }
    }

    // ------------------------------------------------------------------
    // Admin features
    // ------------------------------------------------------------------

    private void addListing() {
        System.out.println("Category: 1=COURSE 2=CAFE 3=STUDYSPOT 4=PARTY");
        int pick = readInt("Choose: ");
        tryAction("Adding listing", () -> {
            String category = pick == 1 ? "COURSE" : pick == 2 ? "CAFE"
                    : pick == 3 ? "STUDYSPOT" : "PARTY";
            String id = items.nextId(category);
            RateableItem newItem;
            if ("COURSE".equals(category)) {
                String code = readLine("Course code (e.g. WIX1002): ").toUpperCase();
                String title = readLine("Course title: ");
                String faculty = readLine("Faculty: ");
                int credits = readInt("Credits: ");
                newItem = new Course(id, code, title, faculty, "ALL", credits);
            } else {
                String name = readLine("Name: ");
                String description = readLine("Description: ");
                if ("PARTY".equals(category)) {
                    newItem = new umrate.model.StudentParty(id, name, description);
                } else {
                    String location = readLine("Location: ");
                    newItem = "CAFE".equals(category)
                            ? new umrate.model.Cafe(id, name, description, location)
                            : new umrate.model.StudySpot(id, name, description, location);
                    if (!location.isEmpty()) {
                        newItem.addFact("Location", location);
                    }
                }
            }
            items.addItem(newItem, currentUser);
            files.saveItems(items);
            files.saveDetails(items);
            System.out.println("Listing added with ID " + id);
        });
    }

    private void renameListing() {
        String id = readLine("Item ID to rename (e.g. F001): ").toUpperCase();
        String name = readLine("New name: ");
        tryAction("Renaming " + id, () -> {
            RateableItem item = items.findById(id);
            item.setName(name);
            files.saveItems(items);
            files.saveDetails(items);
            System.out.println("Listing renamed.");
        });
    }

    private void deleteListing() {
        String id = readLine("Item ID to delete (e.g. F001): ").toUpperCase();
        tryAction("Deleting " + id, () -> {
            items.deleteItem(id, currentUser);
            files.saveItems(items);
            files.saveDetails(items);
            System.out.println("Listing deleted.");
        });
    }

    private void moderationDesk() {
        Review[] queue = adminReviewQueue();
        if (queue.length == 0) {
            System.out.println("(nothing flagged or reported)");
            return;
        }
        for (int i = 0; i < queue.length; i++) {
            Review review = queue[i];
            System.out.println("  " + review.getId() + "  "
                    + (Review.FLAGGED.equals(review.getStatus()) ? "[AI-flagged]" : "[reported]")
                    + "  by " + review.getMatricNo()
                    + "  on " + review.getItemId());
            System.out.println("    " + review.getComment());
        }
        String reviewId = readLine("Review ID to handle (empty = back): ").toUpperCase();
        if (reviewId.isEmpty()) {
            return;
        }
        String action = readLine("approve or delete: ").trim().toLowerCase();
        tryAction("Moderation", () -> {
            if ("approve".equals(action)) {
                if (Review.FLAGGED.equals(findReview(reviewId).getStatus())) {
                    reviews.handleFlagged(currentUser, reviewId, true);
                }
                reviews.clearReports(currentUser, reviewId);
            } else if ("delete".equals(action)) {
                reviews.deleteReview(currentUser, reviewId);
            } else {
                throw new InvalidInputException("Type approve or delete");
            }
            files.saveReviews(reviews);
            files.saveVotes(reviews);
            files.saveReports(reviews);
            System.out.println("Done.");
        });
    }

    private Review findReview(String reviewId) throws ReviewNotFoundException {
        Review[] all = reviews.getReviews();
        for (int i = 0; i < reviews.getReviewCount(); i++) {
            if (all[i] != null && all[i].getId().equals(reviewId)) {
                return all[i];
            }
        }
        throw new ReviewNotFoundException("Review not found: " + reviewId);
    }

    private Review[] adminReviewQueue() {
        Review[] all = reviews.getReviews();
        Review[] result = new Review[reviews.getReviewCount()];
        int count = 0;
        for (int i = 0; i < reviews.getReviewCount(); i++) {
            if (Review.FLAGGED.equals(all[i].getStatus()) || hasReport(all[i].getId())) {
                result[count++] = all[i];
            }
        }
        Review[] exact = new Review[count];
        System.arraycopy(result, 0, exact, 0, count);
        return exact;
    }

    private boolean hasReport(String reviewId) {
        String[] ids = reviews.getReportReviewIds();
        for (int i = 0; i < reviews.getReportCount(); i++) {
            if (reviewId.equals(ids[i])) {
                return true;
            }
        }
        return false;
    }

    private void handleSuggestions() {
        Suggestion[] waiting = suggestions.listWaiting();
        if (waiting.length == 0) {
            System.out.println("(no waiting suggestions)");
            return;
        }
        for (int i = 0; i < waiting.length; i++) {
            Suggestion s = waiting[i];
            System.out.println("  " + s.getId() + "  [" + s.getCategory() + "] " + s.getName()
                    + "  supporters: " + s.getSupporterCount() + "  " + s.getDetails());
        }
        String suggestionId = readLine("Suggestion ID to handle (empty = back): ").toUpperCase();
        if (suggestionId.isEmpty()) {
            return;
        }
        String action = readLine("added or rejected: ").trim().toLowerCase();
        tryAction("Suggestion handling", () -> {
            if ("added".equals(action)) {
                // The suggested listing must exist first (option 4 adds it).
                String itemId = readLine("Item ID created for it: ").toUpperCase();
                suggestions.markAdded(suggestionId, itemId, currentUser);
            } else if ("rejected".equals(action)) {
                String reason = readLine("Reason (e.g. Already listed): ");
                suggestions.reject(suggestionId, reason, currentUser);
            } else {
                throw new InvalidInputException("Type added or rejected");
            }
            files.saveSuggestions(suggestions);
            System.out.println("Done.");
        });
    }
}
