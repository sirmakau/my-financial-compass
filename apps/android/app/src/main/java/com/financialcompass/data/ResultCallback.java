package com.financialcompass.data;

/** Async result delivery; callbacks always run on the main thread. */
public interface ResultCallback<T> {
    void onSuccess(T value);

    void onError(String message);
}
