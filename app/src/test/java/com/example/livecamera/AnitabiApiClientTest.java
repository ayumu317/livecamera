package com.example.livecamera;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicReference;

public class AnitabiApiClientTest {

    @Test
    public void noArgClientFailsClearlyInsteadOfCallingMetadataProviders() {
        AtomicReference<Exception> failure = new AtomicReference<>();

        new AnitabiApiClient().searchBangumiSubjectIdByName(
                "LoveLive!",
                new AnitabiApiClient.ApiCallback<Integer>() {
                    @Override
                    public void onSuccess(Integer data) {
                        // Not expected.
                    }

                    @Override
                    public void onFailure(Exception exception) {
                        failure.set(exception);
                    }
                }
        );

        assertNotNull(failure.get());
        assertTrue(failure.get().getMessage().contains("Context"));
    }
}
