package com.buddymc.buddy.msp;

import com.buddymc.buddy.api.mind.ConsentVenues;
import com.buddymc.buddy.api.permission.ConsentDesk;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/** 征询只作通知：Buddy 不提供代答工具，主人在游戏内卡片里答。 */
final class MspConsent implements ConsentVenues.Venue {
    private final ConsentVenues venues;
    private final MspPublisher publisher;
    private boolean registered;

    MspConsent(ConsentVenues venues, MspPublisher publisher) {
        this.venues = venues;
        this.publisher = publisher;
    }

    void register() {
        if (!registered) {
            venues.register(this);
            registered = true;
        }
    }

    void unregister() {
        if (registered) {
            venues.unregister(this);
            registered = false;
        }
    }

    @Override
    public void show(ConsentVenues.Offer offer) {
        JsonObject o = new JsonObject();
        o.addProperty("id", offer.id());
        o.addProperty("companion", offer.companion().toString());
        o.addProperty("companion_name", offer.companionName());
        o.addProperty("doing", offer.doing());
        JsonArray remembers = new JsonArray();
        for (String r : offer.remembers()) remembers.add(r);
        o.add("remembers", remembers);
        publisher.publish("buddy.consent", o);
    }

    @Override
    public void clear(long id, ConsentDesk.Withdrawal why) {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty("why", why == null ? "answered" : why.name().toLowerCase());
        publisher.publish("buddy.consent_cleared", o);
    }
}
