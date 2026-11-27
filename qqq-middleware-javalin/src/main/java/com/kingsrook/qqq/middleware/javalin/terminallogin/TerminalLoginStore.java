/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2026.  Kingsrook, LLC
 * 651 N Broad St Ste 205 # 6917 | Middletown DE 19709 | United States
 * contact@kingsrook.com
 * https://github.com/Kingsrook/
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.kingsrook.qqq.middleware.javalin.terminallogin;


import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;


/*******************************************************************************
 ** Pending server-mediated terminal logins (UI API `terminalLogin`): a CLI or
 ** TUI starts a challenge, a signed-in browser approves it by its short user
 ** code, and the terminal polls for the new session with its secret poll
 ** token plus a PKCE (S256) code verifier.
 **
 ** Only the SHA-256 hash of a poll token is kept.  A challenge lives 300
 ** seconds, is consumed by the poll that sees it APPROVED, DENIED or EXPIRED,
 ** and at most MAX_PENDING are held (expired ones are evicted first, then the
 ** oldest).  Every action is rate limited per client, and failed user code
 ** lookups are capped per client and in total, so codes cannot be guessed.
 **
 ** Thread safe; held in memory on this node.  A cluster behind a load balancer
 ** needs sticky sessions for /qqq/v1/terminalLogin, or a shared store.
 *******************************************************************************/
public class TerminalLoginStore
{
   public static final int TTL_SECONDS      = 300;
   public static final int INTERVAL_SECONDS = 2;
   public static final int MAX_PENDING      = 10_000;

   public static final String USER_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

   private static final Pattern CODE_CHALLENGE_PATTERN = Pattern.compile("[A-Za-z0-9_-]{43,128}");
   private static final Pattern CODE_VERIFIER_PATTERN  = Pattern.compile("[A-Za-z0-9._~-]{43,128}");
   private static final Pattern USER_CODE_PATTERN      = Pattern.compile("[" + USER_CODE_ALPHABET + "]{8}");

   private static final Duration RATE_WINDOW                 = Duration.ofMinutes(1);
   private static final Duration FAILED_LOOKUP_WINDOW        = Duration.ofMinutes(15);
   private static final int      MAX_FAILED_LOOKUPS          = 20;
   private static final int      MAX_GLOBAL_FAILED_LOOKUPS   = 1_000;
   private static final int      MAX_RATE_BUCKETS            = 50_000;
   private static final String   GLOBAL_FAILED_LOOKUP_BUCKET = "*";

   private static final SecureRandom RANDOM = new SecureRandom();

   private static TerminalLoginStore instance = new TerminalLoginStore();

   private static volatile boolean enabled            = true;
   private static volatile boolean serveFrontendNext  = false;

   private final Map<String, Challenge> byPollTokenHash = new ConcurrentHashMap<>();
   private final Map<String, Challenge> byUserCode      = new ConcurrentHashMap<>();
   private final Map<String, Counter>   rateCounters    = new ConcurrentHashMap<>();
   private final Map<String, Counter>   failedLookups   = new ConcurrentHashMap<>();

   private Clock clock = Clock.systemUTC();



   /*******************************************************************************
    ** The states of a challenge.
    *******************************************************************************/
   public enum Status
   {
      PENDING, APPROVED, DENIED, EXPIRED
   }



   /*******************************************************************************
    ** Actions, each rate limited per client per minute.
    *******************************************************************************/
   public enum Action
   {
      START(30), LOOKUP(60), COMPLETE(30), APPROVE(30), DENY(30), POLL(120);

      private final int perMinute;



      /*******************************************************************************
       ** Constructor
       *******************************************************************************/
      Action(int perMinute)
      {
         this.perMinute = perMinute;
      }
   }



   /*******************************************************************************
    ** One pending terminal login.  Mutable state is guarded by the challenge's
    ** own monitor.
    *******************************************************************************/
   public static final class Challenge
   {
      private final String  pollTokenHash;
      private final String  userCode;
      private final String  codeChallenge;
      private final String  clientName;
      private final String  clientHost;
      private final String  clientChannel;
      private final Instant createdAt;
      private final Instant expiresAt;

      private Status              status = Status.PENDING;
      private String              sessionUUID;
      private String              authType;
      private Map<String, String> user;



      /*******************************************************************************
       ** Constructor
       *******************************************************************************/
      private Challenge(String pollTokenHash, String userCode, String codeChallenge, String clientName, String clientHost, String clientChannel, Instant createdAt)
      {
         this.pollTokenHash = pollTokenHash;
         this.userCode = userCode;
         this.codeChallenge = codeChallenge;
         this.clientName = clientName;
         this.clientHost = clientHost;
         this.clientChannel = clientChannel;
         this.createdAt = createdAt;
         this.expiresAt = createdAt.plusSeconds(TTL_SECONDS);
      }



      /*******************************************************************************
       ** The user code, formatted XXXX-XXXX.
       *******************************************************************************/
      public String getFormattedUserCode()
      {
         return (formatUserCode(userCode));
      }



      /*******************************************************************************
       ** Getter for clientName
       *******************************************************************************/
      public String getClientName()
      {
         return (clientName);
      }



      /*******************************************************************************
       ** Getter for clientHost
       *******************************************************************************/
      public String getClientHost()
      {
         return (clientHost);
      }



      /*******************************************************************************
       ** Getter for clientChannel
       *******************************************************************************/
      public String getClientChannel()
      {
         return (clientChannel);
      }



      /*******************************************************************************
       ** Getter for expiresAt
       *******************************************************************************/
      public Instant getExpiresAt()
      {
         return (expiresAt);
      }



      /*******************************************************************************
       ** Status at the given time (a pending challenge past its expiry is EXPIRED).
       *******************************************************************************/
      synchronized Status statusAt(Instant now)
      {
         if(status == Status.PENDING && !now.isBefore(expiresAt))
         {
            status = Status.EXPIRED;
         }
         return (status);
      }
   }



   /*******************************************************************************
    ** What start returns to the terminal (the poll token is never stored).
    *******************************************************************************/
   public record Started(String pollToken, String userCode, int expiresIn, int interval)
   {
   }



   /*******************************************************************************
    ** What a poll sees: the status, and when APPROVED the session.
    *******************************************************************************/
   public record PollResult(Status status, String authType, String sessionUUID, Map<String, String> user)
   {
   }



   /*******************************************************************************
    ** The store this node uses.
    *******************************************************************************/
   public static TerminalLoginStore getInstance()
   {
      return (instance);
   }



   /*******************************************************************************
    ** Replace the store (tests).
    *******************************************************************************/
   public static void setInstance(TerminalLoginStore store)
   {
      instance = store;
   }



   /*******************************************************************************
    ** Whether terminalLogin is enabled (QApplicationJavalinServer
    ** withTerminalLoginEnabled; on by default).
    *******************************************************************************/
   public static boolean isEnabled()
   {
      return (enabled);
   }



   /*******************************************************************************
    ** Setter for enabled
    *******************************************************************************/
   public static void setEnabled(boolean enabled)
   {
      TerminalLoginStore.enabled = enabled;
   }



   /*******************************************************************************
    ** Whether the Next UI is served (verification goes to its /terminal-login).
    *******************************************************************************/
   public static boolean isServeFrontendNext()
   {
      return (serveFrontendNext);
   }



   /*******************************************************************************
    ** Setter for serveFrontendNext
    *******************************************************************************/
   public static void setServeFrontendNext(boolean serveFrontendNext)
   {
      TerminalLoginStore.serveFrontendNext = serveFrontendNext;
   }



   /*******************************************************************************
    ** Use another clock (tests).
    *******************************************************************************/
   public TerminalLoginStore withClock(Clock clock)
   {
      this.clock = clock;
      return (this);
   }



   /*******************************************************************************
    ** Whether a code challenge is a valid S256 challenge (43-128 base64url).
    *******************************************************************************/
   public static boolean isValidCodeChallenge(String codeChallenge)
   {
      return (codeChallenge != null && CODE_CHALLENGE_PATTERN.matcher(codeChallenge).matches());
   }



   /*******************************************************************************
    ** Whether a code verifier is a valid PKCE verifier (43-128 characters).
    *******************************************************************************/
   public static boolean isValidCodeVerifier(String codeVerifier)
   {
      return (codeVerifier != null && CODE_VERIFIER_PATTERN.matcher(codeVerifier).matches());
   }



   /*******************************************************************************
    ** A user code without spaces or hyphens, upper-cased; null unless it is 8
    ** characters of the user code alphabet.
    *******************************************************************************/
   public static String normalizeUserCode(String userCode)
   {
      if(userCode == null || userCode.length() > 32)
      {
         return (null);
      }
      String normalized = userCode.replaceAll("[\\s-]", "").toUpperCase();
      return (USER_CODE_PATTERN.matcher(normalized).matches() ? normalized : null);
   }



   /*******************************************************************************
    ** XXXX-XXXX
    *******************************************************************************/
   public static String formatUserCode(String normalized)
   {
      return (normalized.substring(0, 4) + "-" + normalized.substring(4));
   }



   /*******************************************************************************
    ** Up to 64 printable characters (control and non-printable characters
    ** removed, whitespace collapsed); null when nothing is left.
    *******************************************************************************/
   public static String sanitizeLabel(String value)
   {
      if(value == null)
      {
         return (null);
      }
      StringBuilder rs = new StringBuilder();
      value.codePoints()
         .map(cp -> Character.isWhitespace(cp) ? ' ' : cp)
         .filter(cp -> cp == ' ' || (!Character.isISOControl(cp) && Character.isDefined(cp) && Character.getType(cp) != Character.FORMAT
            && Character.getType(cp) != Character.PRIVATE_USE && Character.getType(cp) != Character.SURROGATE))
         .forEach(rs::appendCodePoint);
      String collapsed = rs.toString().replaceAll(" {2,}", " ").strip();
      if(collapsed.codePointCount(0, collapsed.length()) > 64)
      {
         collapsed = collapsed.substring(0, collapsed.offsetByCodePoints(0, 64)).strip();
      }
      return (collapsed.isEmpty() ? null : collapsed);
   }



   /*******************************************************************************
    ** base64url (no padding) of the SHA-256 of a string.
    *******************************************************************************/
   public static String sha256Base64Url(String value)
   {
      try
      {
         byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.US_ASCII));
         return (Base64.getUrlEncoder().withoutPadding().encodeToString(digest));
      }
      catch(NoSuchAlgorithmException e)
      {
         throw (new IllegalStateException(e));
      }
   }



   /*******************************************************************************
    ** Start a challenge.
    *******************************************************************************/
   public Started start(String codeChallenge, String clientName, String clientHost, String clientChannel)
   {
      Instant now = clock.instant();
      makeRoom(now);

      byte[] tokenBytes = new byte[32];
      RANDOM.nextBytes(tokenBytes);
      String pollToken     = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
      String pollTokenHash = sha256Base64Url(pollToken);

      while(true)
      {
         String    userCode  = newUserCode();
         Challenge challenge = new Challenge(pollTokenHash, userCode, codeChallenge, clientName, clientHost, clientChannel, now);
         if(byUserCode.putIfAbsent(userCode, challenge) == null)
         {
            byPollTokenHash.put(pollTokenHash, challenge);
            return (new Started(pollToken, formatUserCode(userCode), TTL_SECONDS, INTERVAL_SECONDS));
         }
      }
   }



   /*******************************************************************************
    ** The pending, unexpired challenge with this user code, or null.
    *******************************************************************************/
   public Challenge findPending(String userCode)
   {
      String normalized = normalizeUserCode(userCode);
      if(normalized == null)
      {
         return (null);
      }
      Challenge challenge = byUserCode.get(normalized);
      if(challenge == null || challenge.statusAt(clock.instant()) != Status.PENDING)
      {
         return (null);
      }
      return (challenge);
   }



   /*******************************************************************************
    ** Seconds until a challenge expires (at least 0).
    *******************************************************************************/
   public int expiresIn(Challenge challenge)
   {
      return ((int) Math.max(0, Duration.between(clock.instant(), challenge.getExpiresAt()).toSeconds()));
   }



   /*******************************************************************************
    ** Approve a pending challenge with its new session: false when the code is
    ** not (or no longer) pending.
    *******************************************************************************/
   public boolean approve(String userCode, String sessionUUID, String authType, Map<String, String> user)
   {
      Challenge challenge = findPending(userCode);
      if(challenge == null)
      {
         return (false);
      }
      synchronized(challenge)
      {
         if(challenge.statusAt(clock.instant()) != Status.PENDING || byUserCode.get(challenge.userCode) != challenge)
         {
            return (false);
         }
         challenge.status = Status.APPROVED;
         challenge.sessionUUID = sessionUUID;
         challenge.authType = authType;
         challenge.user = user == null ? Map.of() : new LinkedHashMap<>(user);
         return (true);
      }
   }



   /*******************************************************************************
    ** Deny a pending challenge: false when the code is not (or no longer)
    ** pending.
    *******************************************************************************/
   public boolean deny(String userCode)
   {
      Challenge challenge = findPending(userCode);
      if(challenge == null)
      {
         return (false);
      }
      synchronized(challenge)
      {
         if(challenge.statusAt(clock.instant()) != Status.PENDING)
         {
            return (false);
         }
         challenge.status = Status.DENIED;
         return (true);
      }
   }



   /*******************************************************************************
    ** Poll a challenge by its poll token and PKCE verifier: null when either is
    ** wrong or the challenge is gone (the caller cannot tell which).  A poll that
    ** sees APPROVED, DENIED or EXPIRED consumes the challenge.
    *******************************************************************************/
   public PollResult poll(String pollToken, String codeVerifier)
   {
      if(pollToken == null || pollToken.length() > 128 || !isValidCodeVerifier(codeVerifier))
      {
         return (null);
      }
      Challenge challenge = byPollTokenHash.get(sha256Base64Url(pollToken));
      if(challenge == null)
      {
         return (null);
      }
      byte[] expected = challenge.codeChallenge.getBytes(StandardCharsets.US_ASCII);
      byte[] actual   = sha256Base64Url(codeVerifier).getBytes(StandardCharsets.US_ASCII);
      if(!MessageDigest.isEqual(expected, actual))
      {
         return (null);
      }

      synchronized(challenge)
      {
         Status status = challenge.statusAt(clock.instant());
         if(status == Status.PENDING)
         {
            return (new PollResult(Status.PENDING, null, null, null));
         }

         ///////////////////////////////////////////////////////
         // terminal states are seen once: consume atomically //
         ///////////////////////////////////////////////////////
         if(!byPollTokenHash.remove(challenge.pollTokenHash, challenge))
         {
            return (null);
         }
         byUserCode.remove(challenge.userCode, challenge);
         return (status == Status.APPROVED
            ? new PollResult(status, challenge.authType, challenge.sessionUUID, challenge.user)
            : new PollResult(status, null, null, null));
      }
   }



   /*******************************************************************************
    ** Count an action by a client: false when it is over its per-minute limit.
    *******************************************************************************/
   public boolean allow(String clientKey, Action action)
   {
      Instant now = clock.instant();
      pruneCounters(rateCounters, now, RATE_WINDOW);
      Counter counter = rateCounters.computeIfAbsent(action.name() + "|" + clientKey, k -> new Counter(now));
      return (counter.increment(now, RATE_WINDOW) <= action.perMinute);
   }



   /*******************************************************************************
    ** Whether user code lookups are blocked for this client (too many failed
    ** lookups by it, or by everyone).
    *******************************************************************************/
   public boolean isLookupBlocked(String clientKey)
   {
      Instant now = clock.instant();
      return (count(failedLookups.get(clientKey), now, FAILED_LOOKUP_WINDOW) >= MAX_FAILED_LOOKUPS
         || count(failedLookups.get(GLOBAL_FAILED_LOOKUP_BUCKET), now, FAILED_LOOKUP_WINDOW) >= MAX_GLOBAL_FAILED_LOOKUPS);
   }



   /*******************************************************************************
    ** Count a lookup of a code that is not pending.
    *******************************************************************************/
   public void recordFailedLookup(String clientKey)
   {
      Instant now = clock.instant();
      pruneCounters(failedLookups, now, FAILED_LOOKUP_WINDOW);
      failedLookups.computeIfAbsent(clientKey, k -> new Counter(now)).increment(now, FAILED_LOOKUP_WINDOW);
      failedLookups.computeIfAbsent(GLOBAL_FAILED_LOOKUP_BUCKET, k -> new Counter(now)).increment(now, FAILED_LOOKUP_WINDOW);
   }



   /*******************************************************************************
    ** Number of challenges held (tests).
    *******************************************************************************/
   public int size()
   {
      return (byPollTokenHash.size());
   }



   /*******************************************************************************
    ** Drop expired challenges (kept a while past expiry so a poll can still see
    ** EXPIRED); when full, evict expired ones first, then the oldest.
    *******************************************************************************/
   private void makeRoom(Instant now)
   {
      Instant forgetBefore = now.minusSeconds(TTL_SECONDS);
      byPollTokenHash.values().removeIf(c -> c.expiresAt.isBefore(forgetBefore) && removeUserCode(c));

      if(byPollTokenHash.size() < MAX_PENDING)
      {
         return;
      }
      byPollTokenHash.values().removeIf(c -> c.statusAt(now) == Status.EXPIRED && removeUserCode(c));
      while(byPollTokenHash.size() >= MAX_PENDING)
      {
         Challenge oldest = byPollTokenHash.values().stream().min(Comparator.comparing(c -> c.createdAt)).orElse(null);
         if(oldest == null)
         {
            break;
         }
         byPollTokenHash.remove(oldest.pollTokenHash, oldest);
         removeUserCode(oldest);
      }
   }



   /*******************************************************************************
    ** Remove a challenge's user code entry (true, for use in removeIf).
    *******************************************************************************/
   private boolean removeUserCode(Challenge challenge)
   {
      byUserCode.remove(challenge.userCode, challenge);
      return (true);
   }



   /*******************************************************************************
    ** 8 random characters of the user code alphabet.
    *******************************************************************************/
   private static String newUserCode()
   {
      StringBuilder rs = new StringBuilder(8);
      for(int i = 0; i < 8; i++)
      {
         rs.append(USER_CODE_ALPHABET.charAt(RANDOM.nextInt(USER_CODE_ALPHABET.length())));
      }
      return (rs.toString());
   }



   /*******************************************************************************
    ** A counter's count in its current window (0 for none or a stale one).
    *******************************************************************************/
   private static int count(Counter counter, Instant now, Duration window)
   {
      return (counter == null ? 0 : counter.current(now, window));
   }



   /*******************************************************************************
    ** Drop stale counters once there are many.
    *******************************************************************************/
   private static void pruneCounters(Map<String, Counter> counters, Instant now, Duration window)
   {
      if(counters.size() > MAX_RATE_BUCKETS)
      {
         counters.values().removeIf(counter -> counter.isStale(now, window));
         if(counters.size() > MAX_RATE_BUCKETS)
         {
            counters.clear();
         }
      }
   }



   /*******************************************************************************
    ** A fixed-window counter.
    *******************************************************************************/
   private static final class Counter
   {
      private Instant windowStart;
      private int     count;



      /*******************************************************************************
       ** Constructor
       *******************************************************************************/
      private Counter(Instant windowStart)
      {
         this.windowStart = windowStart;
      }



      /*******************************************************************************
       ** Add one, starting a new window when the current one is over.
       *******************************************************************************/
      private synchronized int increment(Instant now, Duration window)
      {
         if(!now.isBefore(windowStart.plus(window)))
         {
            windowStart = now;
            count = 0;
         }
         return (++count);
      }



      /*******************************************************************************
       ** The count in the current window.
       *******************************************************************************/
      private synchronized int current(Instant now, Duration window)
      {
         return (isStale(now, window) ? 0 : count);
      }



      /*******************************************************************************
       ** Whether the window is over.
       *******************************************************************************/
      private synchronized boolean isStale(Instant now, Duration window)
      {
         return (!now.isBefore(windowStart.plus(window)));
      }
   }
}
