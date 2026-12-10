package com.imbatok.mod;

import android.content.SharedPreferences;

import com.ss.android.ugc.aweme.feed.model.Aweme;
import com.ss.android.ugc.aweme.feed.model.FeedItemList;

import java.util.ArrayList;
import java.util.List;

/**
 * The advertisements, taken out of the page before anything sees it.
 *
 * TikTok's feed arrives as a `FeedItemList`, and every post in it says for
 * itself whether it is an advertisement -- `Aweme.isAd()`, a real name in a
 * real model. So the ads are dropped where the page is read rather than hidden
 * on each screen that might draw one: `FeedItemList.getItems()` is rewritten
 * to come through here, and what comes back is the same list without them.
 *
 * Answering `isAd()` with false instead would be the wrong lever. The post
 * would still be in the feed; it would simply stop being labelled as an
 * advertisement, which is worse than leaving it alone.
 *
 * Whatever cannot be understood is passed through untouched. A feed with no
 * ads is a preference; a feed that does not load is a broken app.
 */
public final class Feed {

    private Feed() {}

    static void reloadSettings(){cached=null;cachedLive=null;cachedSuggestions=null;cachedPhotos=null;cachedStories=null;}
    public static final String KEY = "hide_ads";
    public static final String KEY_LIVE = "hide_live";
    public static final String KEY_PHOTOS = "hide_photos";
    public static final String KEY_STORIES="hide_stories",KEY_SUGGESTIONS="hide_suggestions";

    private static volatile Boolean cached, cachedLive, cachedSuggestions, cachedPhotos, cachedStories;

    public static boolean isEnabled() {
        // 2.2.2: adverts are always hidden, and that is no longer a switch
        return true;
    }

    public static void setEnabled(boolean enabled) {
        cached = enabled;
        SharedPreferences prefs = prefs();
        if (prefs != null) prefs.edit().putBoolean(KEY, enabled).apply();
    }

    // --------------------------------------------- what else to leave out

    public static boolean hides(String key) {
        Boolean known = cacheFor(key);
        if (known != null) return known;
        SharedPreferences prefs = prefs();
        if (prefs == null) return false;
        boolean val = prefs.getBoolean(key, false);
        setCacheFor(key, val);
        return val;
    }

    public static void setHides(String key, boolean on) {
        setCacheFor(key, on);
        SharedPreferences prefs = prefs();
        if (prefs != null) prefs.edit().putBoolean(key, on).apply();
    }

    private static Boolean cacheFor(String key) {
        if (KEY_LIVE.equals(key)) return cachedLive;
        if (KEY_SUGGESTIONS.equals(key)) return cachedSuggestions;
        if (KEY_PHOTOS.equals(key)) return cachedPhotos;
        if (KEY_STORIES.equals(key)) return cachedStories;
        return null;
    }

    private static void setCacheFor(String key, boolean val) {
        if (KEY_LIVE.equals(key)) cachedLive = val;
        else if (KEY_SUGGESTIONS.equals(key)) cachedSuggestions = val;
        else if (KEY_PHOTOS.equals(key)) cachedPhotos = val;
        else if (KEY_STORIES.equals(key)) cachedStories = val;
    }

    /** TikTok's own number for a live room in the feed. */
    private static final int LIVE = 101;

    private static boolean isLive(Aweme post) {
        try {
            if (post.getAwemeType() == LIVE) return true;
            if (post.getLiveId() != 0) return true;
            return post.getRoomFeedCellStruct() != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isPhotos(Aweme post) {
        try {
            return post.getPhotoModeImageInfo() != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Your own post, which is never hidden from you.
     *
     * These filters are for recommendations, but every list of posts goes
     * through the same place, including your own profile. Turn off photo
     * posts and your own vanish from your own page.
     */
    private static boolean mine(Aweme post) {
        try {
            String me = Account.id();
            if (me == null || me.length() == 0) return false;
            return me.equals(post.getAuthorUid());
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Made outside the dates the person chose; their own posts and live rooms stay. */
    private static boolean outOfDates(Aweme post) {
        try {
            if (mine(post) || isLive(post) || advert(post)) return false;
            return FeedDates.leavesOut(NativeRead.number(NativeRead.get(post, "getCreateTime")));
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Whether this post is one the person asked not to see. */
    private static boolean unwanted(Object item, boolean ads, boolean live, boolean photos) {
        if (!(item instanceof Aweme)) return false;
        Aweme post = (Aweme) item;
        if (mine(post)) return false;
        try {
            if (ads && advert(post)) return true;
            if (live && isLive(post)) return true;
            if (isLive(post)) return false;   // a room is neither a photo nor a video
            if (photos && isPhotos(post)) return true;
            if (Tags.blocks(post)) return true;
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** isAd() in 47.2.41 also requires awemeRawAd != null. The server's explicit
     * _isAd flag must still exclude an ad while its payload is missing/loading.
     * A raw-ad payload alone is deliberately insufficient for organic posts. */
    static boolean advert(Object post){
        if(!(post instanceof Aweme))return false;
        return ((Aweme)post).isAd() || Boolean.TRUE.equals(NativeRead.field(post,"_isAd"));
    }
    private static boolean isLiveItem(Object item, Object post) {
        if (post instanceof Aweme && isLive((Aweme) post)) return true;
        if (item == null) return false;
        try {
            if (Boolean.TRUE.equals(NativeRead.get(item, "isLive"))) return true;
            if (NativeRead.get(item, "getLiveRoom") != null) return true;
            if (NativeRead.get(item, "getRoomFeedCellStruct") != null) return true;
            if (NativeRead.get(item, "getLiveCard") != null) return true;
            if (NativeRead.get(item, "getSearchLiveList") != null) return true;
            if (NativeRead.get(item, "getLiveList") != null) return true;
            Object dyn = NativeRead.get(item, "getDynamicPatch");
            if (dyn != null) {
                String schema = NativeRead.string(NativeRead.get(dyn, "getSchema"));
                String rtype = schema == null ? "" : schema.toLowerCase(java.util.Locale.ROOT);
                if (rtype.contains("live_card") || rtype.contains("live_room") || rtype.contains("popular_live")) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isSuggestionItem(Object item, Object post) {
        Object target = post != null ? post : item;
        if (target == null) return false;
        if (target instanceof Aweme && mine((Aweme) target)) return false;
        if (socialRepost(target)) return false;
        if (suggestion(target)) return true;
        if (target instanceof Aweme) {
            Aweme aw = (Aweme) target;
            try {
                int atype = aw.getAwemeType();
                if ((atype == 150 || atype == 151 || atype == 160) && NativeRead.get(aw, "getVideo") == null) return true;
                if (NativeRead.get(aw, "getRecommendUsers") != null || NativeRead.get(aw, "getCardInsertInfo") != null) return true;
            } catch (Throwable ignored) {}
        }
        if (item != null && item != target) {
            if (NativeRead.number(NativeRead.get(item, "getRecommendCardType")) > 0) return true;
            if (NativeRead.get(item, "getRecommendUsers") != null) return true;
            if (NativeRead.number(NativeRead.get(item, "getRecType")) > 0) return true;
            if (NativeRead.number(NativeRead.get(item, "getCardInsertType")) > 0) return true;
            try {
                Object dyn = NativeRead.get(item, "getDynamicPatch");
                if (dyn != null) {
                    String schema = NativeRead.string(NativeRead.get(dyn, "getSchema"));
                    String rtype = schema == null ? "" : schema.toLowerCase(java.util.Locale.ROOT);
                    if (rtype.contains("recommend_user") || rtype.contains("may_like") || rtype.contains("suggested_account") || rtype.contains("maf_")) {
                        return true;
                    }
                }
            } catch (Throwable ignored) {}
        }
        return NativeRead.get(target, "getRecommendUsers") != null && !(target instanceof Aweme);
    }

    /** Native getter/ingress hook: filters ads, Popular Live blocks, and You Might Like cards cleanly without leaving gaps. */
    public static List withoutAds(List items){
        if(items==null || !isEnabled())return items;
        boolean hideLive = hides(KEY_LIVE);
        boolean hideSuggestions = hides(KEY_SUGGESTIONS);
        ArrayList kept=null;
        for(int i=0;i<items.size();i++){
            Object item=items.get(i);
            Object post=item instanceof Aweme?item:NativeRead.get(item,"getAweme");
            boolean card=!(item instanceof Aweme) && (NativeRead.get(item,"getPreciseAd")!=null || NativeRead.get(item,"getAiAdCard")!=null);
            boolean drop = advert(post) || card;
            if (!drop && hideLive && isLiveItem(item, post)) drop = true;
            if (!drop && hideSuggestions && isSuggestionItem(item, post)) drop = true;
            if(drop){if(kept==null){kept=new ArrayList(items.size());kept.addAll(items.subList(0,i));}}
            else if(kept!=null)kept.add(item);
        }
        return kept==null?items:kept;
    }
    public static List searchItems(com.ss.android.ugc.aweme.search.pages.result.topsearch.core.model.SearchMixFeedList page){
        if(page==null)return null;
        List given=page.mItems,kept=withoutAds(given);
        // Some people search and are told at once that nothing was found. Whether TikTok
        // had nothing to show or the mod took it all away is the first thing to know.
        int had=given==null?-1:given.size(),left=kept==null?-1:kept.size();
        if(had<=0||left!=had)Diary.note("search: a page of "+(had<0?"nothing at all":had+" from TikTok")+(left!=had?", "+left+" after the mod":""));
        return kept;
    }
    public static List rawItems(FeedItemList page){return page==null?null:withoutAds(page.items);}

    private static SharedPreferences prefs() {
        try {
            android.content.Context context = ImbaTok.context();
            if (context == null) return null;
            return context.getSharedPreferences(ImbaTok.PREFS, android.content.Context.MODE_PRIVATE);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** A social repost card is not a suggested-account card. Preserve its native data. */
    static boolean socialRepost(Object post){return NativeRead.get(post,"getUpvoteReason")!=null || NativeRead.get(post,"getUpvoteInfo")!=null || NativeRead.get(post,"getUpvotePreload")!=null;}
    static boolean suggestion(Object post){
        if(NativeRead.number(NativeRead.get(post,"getRecommendCardType"))<=0)return false;
        if(socialRepost(post))return false;
        return true;
    }

    /** How many have been dropped since the process started, for the diary. */
    private static int dropped;
    private static long reportedAt;

    // ------------------------------------------------ where the call lands

    /**
     * Every `FeedItemList.getItems()` in TikTok's bytecode comes here first.
     *
     * The list is only rebuilt when there is something to leave out -- the
     * ordinary page comes back as the very object the app asked for, which
     * keeps this out of the way of everything that reads a feed and is not
     * looking for advertisements.
     */
    public static List getItems(FeedItemList page) {
        if (page == null) return null;
        long probe = Probe.start();
        List out = without(page.getItems());
        Probe.stop(Probe.FEED, probe);
        return out;
    }

    /** A page of posts without the ones nobody asked to see (uses in-memory cache; zero disk I/O on scroll). */
    private static List without(List items) {
        if (items == null) return items;
        boolean ads = isEnabled();
        boolean live = hides(KEY_LIVE);
        boolean photos = hides(KEY_PHOTOS);
        boolean stories = hides(KEY_STORIES);
        boolean suggestions = hides(KEY_SUGGESTIONS);
        boolean authors=!FeedBlacklist.items().isEmpty() || !FeedBlacklist.cards().isEmpty();
        // a hashtag somebody blocked is a reason to look at the page too
        boolean others=!Tags.all().isEmpty();
        boolean dated=FeedDates.active();
        if (!ads && !live && !photos && !stories && !suggestions && !authors && !others && !dated) {
            return Plugins.feed(items);
        }
        try {
            int out=0,index=0;
            List kept=null;
            for(Object item:items) {
                Object post = item instanceof Aweme ? item : NativeRead.get(item, "getAweme");
                boolean extra=(item instanceof Aweme && ((stories && !socialRepost(item) && Boolean.TRUE.equals(NativeRead.get(item,"getIsTikTokStory")))
                        || (authors && FeedBlacklist.hides(item))
                        || (dated && outOfDates((Aweme)item))))
                        || (live && isLiveItem(item, post))
                        || (suggestions && isSuggestionItem(item, post));
                if(extra || unwanted(item,ads,live,photos)) {
                    if(kept==null){kept=new ArrayList(items.size());kept.addAll(items.subList(0,index));}
                    out++;
                } else if(kept!=null)kept.add(item);
                index++;
            }
            if(kept==null)return Plugins.feed(items);
            synchronized(Feed.class) {
                dropped+=out;long now=System.currentTimeMillis();
                if(now-reportedAt>=1000L){reportedAt=now;Diary.note("feed: " + out + " left out, " + dropped + " so far");}
            }
            return Plugins.feed(kept);
        } catch (Throwable error) {
            Diary.note("feed: leaving the page alone, " + error);
            return items;
        }
    }
}
