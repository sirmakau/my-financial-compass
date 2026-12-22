package com.financialcompass.data;

import android.os.Handler;
import android.os.Looper;

import com.financialcompass.model.Account;
import com.financialcompass.model.Category;
import com.financialcompass.model.MealCombo;
import com.financialcompass.model.DashboardSummary;
import com.financialcompass.model.ParsedMpesa;
import com.financialcompass.model.ReportsSummary;
import com.financialcompass.model.SmsInboxItem;
import com.financialcompass.model.TransactionsPage;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Read side of the finance API. The dashboard is fetched with a valid access
 * token; one refresh-and-retry covers an access token that expired in transit.
 */
public final class FinanceRepository {

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private final AuthRepository auth;

    public FinanceRepository(AuthRepository auth) {
        this.auth = auth;
    }

    public void loadDashboard(ResultCallback<DashboardSummary> callback) {
        EXECUTOR.execute(() -> {
            try {
                ApiClient.Result result = withAuth(token ->
                        ApiClient.get("/api/v1/dashboard/summary", token));
                if (!result.isSuccessful() || result.json == null) {
                    deliverError(callback, result.errorMessage);
                    return;
                }
                DashboardSummary summary = DashboardSummary.fromJson(result.json);
                MAIN.post(() -> callback.onSuccess(summary));
            } catch (IOException e) {
                deliverError(callback, e.getMessage() == null
                        ? "Could not load the dashboard."
                        : e.getMessage());
            }
        });
    }

    public void loadAccounts(ResultCallback<List<Account>> callback) {
        EXECUTOR.execute(() -> {
            try {
                ApiClient.Result result = withAuth(token ->
                        ApiClient.get("/api/v1/accounts", token));
                if (!result.isSuccessful() || result.json == null) {
                    deliverError(callback, result.errorMessage);
                    return;
                }
                List<Account> accounts = Account.listFromJson(result.json);
                MAIN.post(() -> callback.onSuccess(accounts));
            } catch (IOException e) {
                deliverError(callback, ApiClient.networkError(e));
            }
        });
    }

    public void createAccount(String name, String type, double balance, Double interestRate,
                              Double creditLimit, String subtype, String notes,
                              ResultCallback<Account> callback) {
        EXECUTOR.execute(() -> {
            try {
                JSONObject body = new JSONObject()
                        .put("name", name)
                        .put("type", type)
                        .put("balance", balance);
                if (subtype != null) {
                    body.put("subtype", subtype);
                }
                if (notes != null) {
                    body.put("notes", notes);
                }
                if (interestRate != null) {
                    body.put("interestRate", interestRate);
                }
                if (creditLimit != null) {
                    body.put("creditLimit", creditLimit);
                }
                ApiClient.Result result = withAuth(token ->
                        ApiClient.post("/api/v1/accounts", body, token));
                if (!result.isSuccessful() || result.json == null) {
                    deliverError(callback, result.errorMessage);
                    return;
                }
                Account account = Account.fromJson(result.json);
                MAIN.post(() -> callback.onSuccess(account));
            } catch (IOException e) {
                deliverError(callback, ApiClient.networkError(e));
            } catch (JSONException e) {
                deliverError(callback, "Could not build the account request.");
            }
        });
    }

    public void loadCategories(ResultCallback<List<Category>> callback) {
        EXECUTOR.execute(() -> {
            try {
                ApiClient.Result result = withAuth(token ->
                        ApiClient.get("/api/v1/categories", token));
                if (!result.isSuccessful() || result.json == null) {
                    deliverError(callback, result.errorMessage);
                    return;
                }
                List<Category> categories = Category.listFromJson(result.json);
                MAIN.post(() -> callback.onSuccess(categories));
            } catch (IOException e) {
                deliverError(callback, ApiClient.networkError(e));
            }
        });
    }

    public void loadTransactions(int limit, int offset, String accountId, String categoryId,
                                 String direction, String query,
                                 ResultCallback<TransactionsPage> callback) {
        StringBuilder path = new StringBuilder("/api/v1/transactions?limit=")
                .append(limit)
                .append("&offset=")
                .append(offset)
                .append("&direction=")
                .append(direction == null ? "all" : direction);
        if (accountId != null && !accountId.isEmpty()) {
            path.append("&accountId=").append(encode(accountId));
        }
        if (categoryId != null && !categoryId.isEmpty()) {
            path.append("&categoryId=").append(encode(categoryId));
        }
        if (query != null && !query.trim().isEmpty()) {
            path.append("&q=").append(encode(query.trim()));
        }
        final String requestPath = path.toString();

        EXECUTOR.execute(() -> {
            try {
                ApiClient.Result result = withAuth(token -> ApiClient.get(requestPath, token));
                if (!result.isSuccessful() || result.json == null) {
                    deliverError(callback, result.errorMessage);
                    return;
                }
                TransactionsPage page = TransactionsPage.fromJson(result.json);
                MAIN.post(() -> callback.onSuccess(page));
            } catch (IOException e) {
                deliverError(callback, ApiClient.networkError(e));
            }
        });
    }

    public void deleteAccount(String accountId, ResultCallback<Boolean> callback) {
        EXECUTOR.execute(() -> {
            try {
                ApiClient.Result result = withAuth(token ->
                        ApiClient.delete("/api/v1/accounts/" + accountId, token));
                if (!result.isSuccessful()) {
                    deliverError(callback, result.errorMessage);
                    return;
                }
                MAIN.post(() -> callback.onSuccess(true));
            } catch (IOException e) {
                deliverError(callback, ApiClient.networkError(e));
            }
        });
    }

    public void accrueInterest(String accountId, ResultCallback<Double> callback) {
        EXECUTOR.execute(() -> {
            try {
                ApiClient.Result result = withAuth(token ->
                        ApiClient.post("/api/v1/accounts/" + accountId + "/accrue-interest",
                                new org.json.JSONObject(), token));
                if (!result.isSuccessful() || result.json == null) {
                    deliverError(callback, result.errorMessage);
                    return;
                }
                double interest = result.json.optDouble("interest", 0);
                MAIN.post(() -> callback.onSuccess(interest));
            } catch (IOException e) {
                deliverError(callback, ApiClient.networkError(e));
            }
        });
    }

    /** Runs a request with a valid token and retries once after a 401. */
    private ApiClient.Result withAuth(AuthenticatedRequest request) throws IOException {
        String token = auth.getValidAccessToken();
        ApiClient.Result result = request.execute(token);
        if (result.status == 401) {
            token = auth.refreshAccessToken();
            result = request.execute(token);
        }
        return result;
    }

    private interface AuthenticatedRequest {
        ApiClient.Result execute(String accessToken) throws IOException;
    }

    public void loadReports(ResultCallback<ReportsSummary> callback) {
        EXECUTOR.execute(() -> {
            try {
                ApiClient.Result result = withAuth(token ->
                        ApiClient.get("/api/v1/reports/summary", token));
                if (!result.isSuccessful() || result.json == null) {
                    deliverError(callback, result.errorMessage);
                    return;
                }
                ReportsSummary summary = ReportsSummary.fromJson(result.json);
                MAIN.post(() -> callback.onSuccess(summary));
            } catch (IOException e) {
                deliverError(callback, ApiClient.networkError(e));
            }
        });
    }

    public void loadSmsInbox(ResultCallback<List<SmsInboxItem>> callback) {
        EXECUTOR.execute(() -> {
            try {
                ApiClient.Result result = withAuth(token ->
                        ApiClient.get("/api/v1/sms-inbox", token));
                if (!result.isSuccessful() || result.json == null) {
                    deliverError(callback, result.errorMessage);
                    return;
                }
                List<SmsInboxItem> items = SmsInboxItem.listFromJson(result.json);
                MAIN.post(() -> callback.onSuccess(items));
            } catch (IOException e) {
                deliverError(callback, ApiClient.networkError(e));
            }
        });
    }

    public void dismissSmsInbox(String id, ResultCallback<Boolean> callback) {
        EXECUTOR.execute(() -> {
            try {
                ApiClient.Result result = withAuth(token ->
                        ApiClient.post("/api/v1/sms-inbox/" + id + "/dismiss",
                                new org.json.JSONObject(), token));
                if (!result.isSuccessful()) {
                    deliverError(callback, result.errorMessage);
                    return;
                }
                MAIN.post(() -> callback.onSuccess(true));
            } catch (IOException e) {
                deliverError(callback, ApiClient.networkError(e));
            }
        });
    }

    public void approveSmsInbox(String id, ResultCallback<Boolean> callback) {
        EXECUTOR.execute(() -> {
            try {
                ApiClient.Result result = withAuth(token ->
                        ApiClient.post("/api/v1/sms-inbox/" + id + "/approve",
                                new org.json.JSONObject(), token));
                if (!result.isSuccessful()) {
                    deliverError(callback, result.errorMessage);
                    return;
                }
                MAIN.post(() -> callback.onSuccess(true));
            } catch (IOException e) {
                deliverError(callback, ApiClient.networkError(e));
            }
        });
    }

    public void updateTransaction(String transactionId, org.json.JSONObject patch,
                                  ResultCallback<Boolean> callback) {
        EXECUTOR.execute(() -> {
            try {
                ApiClient.Result result = withAuth(token ->
                        ApiClient.patch("/api/v1/transactions/" + transactionId, patch, token));
                if (!result.isSuccessful()) {
                    deliverError(callback, result.errorMessage);
                    return;
                }
                MAIN.post(() -> callback.onSuccess(true));
            } catch (IOException e) {
                deliverError(callback, ApiClient.networkError(e));
            }
        });
    }

    public void deleteTransaction(String transactionId, ResultCallback<Boolean> callback) {
        EXECUTOR.execute(() -> {
            try {
                ApiClient.Result result = withAuth(token ->
                        ApiClient.delete("/api/v1/transactions/" + transactionId, token));
                if (!result.isSuccessful()) {
                    deliverError(callback, result.errorMessage);
                    return;
                }
                MAIN.post(() -> callback.onSuccess(true));
            } catch (IOException e) {
                deliverError(callback, ApiClient.networkError(e));
            }
        });
    }

    public void parseMpesa(String messages, List<String> categoryNames,
                           ResultCallback<ParsedMpesa> callback) {
        EXECUTOR.execute(() -> {
            try {
                org.json.JSONArray categoryArray = new org.json.JSONArray();
                if (categoryNames != null) {
                    for (String name : categoryNames) {
                        categoryArray.put(name);
                    }
                }
                org.json.JSONObject body = new org.json.JSONObject()
                        .put("messages", messages)
                        .put("categories", categoryArray);
                ApiClient.Result result = withAuth(token ->
                        ApiClient.post("/api/v1/mpesa/parse", body, token));
                if (!result.isSuccessful() || result.json == null) {
                    deliverError(callback, result.errorMessage);
                    return;
                }
                ParsedMpesa parsed = ParsedMpesa.fromJson(result.json);
                MAIN.post(() -> callback.onSuccess(parsed));
            } catch (IOException e) {
                deliverError(callback, ApiClient.networkError(e));
            } catch (org.json.JSONException e) {
                deliverError(callback, "Could not build the parse request.");
            }
        });
    }

    public void createTransaction(org.json.JSONObject transaction,
                                 ResultCallback<org.json.JSONObject> callback) {
        org.json.JSONArray arr = new org.json.JSONArray();
        arr.put(transaction);
        createTransactionsBatch(arr, callback);
    }

    public void createTransactionsBatch(org.json.JSONArray transactions,
                                       ResultCallback<org.json.JSONObject> callback) {
        EXECUTOR.execute(() -> {
            try {
                org.json.JSONObject body = new org.json.JSONObject().put("transactions", transactions);
                ApiClient.Result result = withAuth(token ->
                        ApiClient.post("/api/v1/transactions/batch", body, token));
                if (!result.isSuccessful() || result.json == null) {
                    deliverError(callback, result.errorMessage);
                    return;
                }
                MAIN.post(() -> callback.onSuccess(result.json));
            } catch (IOException e) {
                deliverError(callback, ApiClient.networkError(e));
            } catch (org.json.JSONException e) {
                deliverError(callback, "Could not build the import request.");
            }
        });
    }

    public void loadFoodCombos(ResultCallback<List<MealCombo>> callback) {
        EXECUTOR.execute(() -> {
            try {
                ApiClient.Result result = withAuth(token ->
                        ApiClient.get("/api/v1/food/combos", token));
                if (!result.isSuccessful() || result.json == null) {
                    deliverError(callback, result.errorMessage);
                    return;
                }
                List<MealCombo> combos = MealCombo.listFromJson(result.json);
                MAIN.post(() -> callback.onSuccess(combos));
            } catch (IOException e) {
                deliverError(callback, ApiClient.networkError(e));
            } catch (org.json.JSONException e) {
                deliverError(callback, "Could not parse food combos.");
            }
        });
    }

    public void ensureFoodSeed(ResultCallback<Integer> callback) {
        EXECUTOR.execute(() -> {
            try {
                ApiClient.Result result = withAuth(token ->
                        ApiClient.post("/api/v1/food/ensure-seed", new org.json.JSONObject(), token));
                if (!result.isSuccessful() || result.json == null) {
                    deliverError(callback, result.errorMessage);
                    return;
                }
                int inserted = result.json.optInt("inserted", 0);
                MAIN.post(() -> callback.onSuccess(inserted));
            } catch (IOException e) {
                deliverError(callback, ApiClient.networkError(e));
            }
        });
    }

    private static <T> void deliverError(ResultCallback<T> callback, String message) {
        MAIN.post(() -> callback.onError(message));
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return value;
        }
    }
}
