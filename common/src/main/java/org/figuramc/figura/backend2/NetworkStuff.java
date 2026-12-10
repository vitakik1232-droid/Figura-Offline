package org.figuramc.figura.backend2;

import com.google.gson.*;
import com.mojang.datafixers.util.Pair;
import com.neovisionaries.ws.client.WebSocket;
import com.neovisionaries.ws.client.WebSocketException;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import org.apache.commons.io.IOUtils;
import org.apache.http.HttpRequest;
import org.apache.http.HttpResponse;
import org.apache.http.client.HttpClient;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpUriRequest;
import org.apache.http.impl.client.HttpClients;
import org.figuramc.figura.FiguraMod;
import org.figuramc.figura.avatar.Avatar;
import org.figuramc.figura.avatar.AvatarManager;
import org.figuramc.figura.avatar.Badges;
import org.figuramc.figura.avatar.UserData;
import org.figuramc.figura.avatar.local.CacheAvatarLoader;
import org.figuramc.figura.backend2.trust.KeyStoreHelper;
import org.figuramc.figura.backend2.websocket.C2SMessageHandler;
import org.figuramc.figura.config.Configs;
import org.figuramc.figura.font.Emojis;
import org.figuramc.figura.gui.FiguraToast;
import org.figuramc.figura.server.avatars.EHashPair;
import org.figuramc.figura.server.packets.c2s.C2SPingPacket;
import org.figuramc.figura.server.packets.s2c.S2CAvatarReadyPacket;
import org.figuramc.figura.server.utils.Hash;
import org.figuramc.figura.utils.FiguraText;
import org.figuramc.figura.utils.RefilledNumber;
import org.figuramc.figura.utils.TextUtils;
import org.figuramc.figura.utils.Version;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

import static org.figuramc.figura.server.utils.Utils.getHash;

public class NetworkStuff {

    protected static HttpClient client;
    protected static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private static final ConcurrentLinkedQueue<Request<HttpAPI>> API_REQUESTS = new ConcurrentLinkedQueue<>();
    private static final ConcurrentLinkedQueue<Request<WebSocket>> WS_REQUESTS = new ConcurrentLinkedQueue<>();
    private static final List<UUID> SUBSCRIPTIONS = new ArrayList<>();
    private static CompletableFuture<Void> tasks;

    private static final int RECONNECT = 6000; //5 min
    private static int authCheck = RECONNECT;

    protected static HttpAPI api;
    protected static WebSocket ws;

    public static int backendStatus = 1;
    public static String disconnectedReason;

    public static boolean debug = false;
    @Nullable
    public static Component motd;

    public static int lastPing, pingsSent, pingsReceived;

    public static Version latestVersion;

    //limits
    private static final RefilledNumber
            uploadRate = new RefilledNumber(),
            downloadRate = new RefilledNumber();
    private static int maxAvatarSize = Integer.MAX_VALUE;
    private static int pingsRateLimit = Integer.MAX_VALUE, pingsSizeLimit = Integer.MAX_VALUE;

    public static void initializeHttpClient() {
        client = KeyStoreHelper.httpClientWithBackendCertificates();
    }
    public static void tick() {
        //limits
        uploadRate.tick();
        downloadRate.tick();

        tickSubscriptions();

        //process requests
        if (isConnected())
            processRequests();

        // process FSB uploaded avatars
        FSB fsb = fsb();
        if (fsb.connected()) {
            S2CAvatarReadyPacket h;
            while ((h = fsb.nextReadyAvatar()) != null) {
                fsbAvatarUploadCompleted(h.avatarId, h.ref);
            }
            if (fsb.pollAvatarDeleted()) {
                fsbDeleteAvatarCompleted();
            }
        }

        //pings counter
        if (lastPing > 0 && FiguraMod.ticks - lastPing >= 20)
            lastPing = pingsSent = pingsReceived = 0;
    }

    private static void tickSubscriptions() {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null) {
            unsubscribeAll();
            return;
        }

        List<UUID> unsub = new ArrayList<>(SUBSCRIPTIONS);
        for (UUID uuid : connection.getOnlinePlayerIds()) {
            unsub.remove(uuid);
            if (!SUBSCRIPTIONS.contains(uuid)) {
                SUBSCRIPTIONS.add(uuid);
                subscribe(uuid);
            }
        }

        for (UUID uuid : unsub) {
            SUBSCRIPTIONS.remove(uuid);
            unsubscribe(uuid);
        }
    }

    private static void processRequests() {
        if (api != null && !API_REQUESTS.isEmpty()) {
            Request<HttpAPI> request;
            while ((request = API_REQUESTS.poll()) != null) {
                Request<HttpAPI> finalRequest = request;
                async(() -> finalRequest.consumer.accept(api));
            }
        }

        if (ws != null && !WS_REQUESTS.isEmpty()) {
            Request<WebSocket> request;
            while ((request = WS_REQUESTS.poll()) != null) {
                Request<WebSocket> finalRequest = request;
                async(() -> finalRequest.consumer.accept(ws));
            }
        }
    }

    protected static void async(Runnable toRun) {
        if (tasks == null || tasks.isDone()) {
            tasks = CompletableFuture.runAsync(toRun);
        } else {
            tasks.thenRun(toRun);
        }
    }

    private static boolean checkUUID(UUID id) {
        if (id.version() != 4) {
            FiguraMod.debug("Voiding request for non v4 UUID \"" + id + "\" (v" + id.version() + ")");
            return true;
        }
        return false;
    }


    // -- token -- //


    public static void auth() {
        // Figura-Offline uses the connected server's FSB, never Mojang or the remote Figura backend.
        if (api != null || ws != null)
            disconnect(null);
        API_REQUESTS.clear();
        WS_REQUESTS.clear();
        backendStatus = 1;
        disconnectedReason = null;
        authCheck = RECONNECT;
    }

    public static void reAuth() {
        auth();
    }

    protected static void authSuccess(String token) {
        FiguraMod.LOGGER.info("Successfully authed with the " + FiguraMod.MOD_NAME + " auth server!");
        disconnectedReason = null;
        connect(token);
    }

    protected static void authFail(String reason) {
        FiguraMod.LOGGER.warn("Failed to auth with the " + FiguraMod.MOD_NAME + " auth server! {}", reason == null ? "" : reason);
        disconnect(reason);
    }


    // -- connection -- //


    public static void connect(String token) {
        if (isConnected())
            disconnect(null);

        backendStatus = 2;
        connectAPI(token);
        connectWS(token);
    }

    private static void fetchMOTD() {
        queueString(Util.NIL_UUID, HttpAPI::getMotd, (code, data) -> {
            responseDebug("motd", code, data);
            if (data != null) motd = Emojis.applyEmojis(TextUtils.tryParseJson(data));
        });
    }

    public static void disconnect(String reason) {
        if (tasks != null) tasks.cancel(true);
        backendStatus = 1;
        disconnectedReason = reason;
        disconnectAPI();
        disconnectWS();
    }


    // -- api stuff -- //


    private static void queueString(UUID owner, Function<HttpAPI, HttpRequest> request, BiConsumer<Integer, String> consumer) {
        API_REQUESTS.add(new Request<>(owner, api -> HttpAPI.runString(request.apply(api), consumer)));
    }

    private static void queueStream(UUID owner, Function<HttpAPI, HttpRequest> request, BiConsumer<Integer, InputStream> consumer) {
        API_REQUESTS.add(new Request<>(owner, api -> HttpAPI.runStream(request.apply(api), consumer)));
    }

    public static void clear(UUID requestOwner) {
        API_REQUESTS.removeIf(request -> request.owner.equals(requestOwner));
    }

    private static void responseDebug(String src, int code, String data) {
        if (debug) FiguraMod.debug("Got response of \"" + src + "\" with code " + code + ":\n\t" + data);
    }

    private static void connectAPI(String token) {
        api = new HttpAPI(token);
        checkVersion();
        setLimits();
    }

    private static void disconnectAPI() {
        api = null;
        clear(Util.NIL_UUID);
    }

    private static void checkAPI() {
        async(() -> {
            if (api == null) {
                reAuth();
                return;
            }

            HttpAPI.runString(api.checkAuth(), (code, data) -> {
                if (code != 200)
                    reAuth();
            });
        });
    }

    public static void checkVersion() {
        queueString(Util.NIL_UUID, HttpAPI::getVersion, (code, data) -> {
            responseDebug("checkVersion", code, data);
            JsonObject json = parser.parse(data).getAsJsonObject();
            int config = Configs.UPDATE_CHANNEL.value;
            latestVersion = new Version(json.get(config <= 1 ? "release" : "prerelease").getAsString());
            if (config == 0)
                return;
            if (latestVersion.compareTo(FiguraMod.VERSION) > 0)
                FiguraToast.sendToast(new FiguraText("toast.new_version"), latestVersion);
        });
    }

    public static void setLimits() {
        queueString(Util.NIL_UUID, HttpAPI::getLimits, (code, data) -> {
            responseDebug("setLimits", code, data);
            JsonObject json = parser.parse(data).getAsJsonObject();

            JsonObject rate = json.getAsJsonObject("rate");
            uploadRate.set(rate.get("upload").getAsInt() * 0.95);
            downloadRate.set(rate.get("download").getAsInt() * 0.95);

            JsonObject limits = json.getAsJsonObject("limits");
            maxAvatarSize = limits.get("maxAvatarSize").getAsInt();

            try {
                pingsRateLimit = rate.get("pingRate").getAsInt();
                pingsSizeLimit = rate.get("pingSize").getAsInt();
            }
            catch (Exception e) {
                pingsRateLimit = 32;
                pingsSizeLimit = 1024;
            }
        });
    }

    public static int pingsRateLimit() {
        return fsb().connected() ? fsb().handshake().pingsRateLimit() : pingsRateLimit;
    }

    public static int pingsSizeLimit() {
        return fsb().connected() ? fsb().handshake().pingsSizeLimit() : pingsSizeLimit;
    }

    static JsonParser parser = new JsonParser();
    public static void getUser(UserData user) {
        boolean fetchUser = fsb().isPlayerConnected(user.id) || FiguraMod.isOffline(user.id);
        if (fsb().connected() && fetchUser) {
            fsb().getUserAndApply(user);
            return;
        }

        getUserFromBackend(user);
    }

    public static void getUserFromBackend(UserData user) {
        // Remote cloud userdata requires account authentication; offline players are served by FSB.
    }

    protected static Set<Hash> hashesAwaitingUpload = new HashSet<>();

    public static void fsbAvatarUploadCompleted(String avatarId, EHashPair target) {
        // something about a server->client attack vector?
        if (!hashesAwaitingUpload.contains(target.hash())) return;
        hashesAwaitingUpload.remove(target.hash());
        FSB fsb = fsb();
        if (fsb.connected()) {
            FiguraToast.sendToast(new FiguraText("backend.upload_success"));
            fsb.equipAvatar(Collections.singletonList(Pair.of(avatarId, target.hash())));
            AvatarManager.localUploaded = true;
        }
    }

    // TODO: multiple modes of upload (Backend, FSB, Backend + FSB)
    public static void uploadAvatar(Avatar avatar, Destination destination) {
        if (avatar == null || avatar.nbt == null || !fsb().connected() || !destination.allowFSB())
            return;

        String id = avatar.id == null || true ? "avatar" : avatar.id; //TODO - profile screen



        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            NbtIo.writeCompressed(avatar.nbt, baos);

            if (destination.allowFSB()) {
                fsb().uploadAvatar(id, baos.toByteArray());
                hashesAwaitingUpload.add(getHash(baos.toByteArray()));
            }

            if (destination.allowBackend()) {
                queueString(Util.NIL_UUID, api -> api.uploadAvatar(id, baos.toByteArray()), (code, data) -> {
                    responseDebug("uploadAvatar", code, data);

                    if (code == 200) {
                        //TODO - profile screen
                        if (!destination.allowFSB()) {
                            // use uploaded main backend only if not also uploading to FSB
                            equipAvatar(Collections.singletonList(Pair.of(avatar.owner, id)));
                            AvatarManager.localUploaded = true;
                        }
                    }

                    //feedback
                    switch (code) {
                        case 200:
                        FiguraToast.sendToast(new FiguraText("backend.upload_success"));
                        break;
                        case 413:
                        FiguraToast.sendToast(new FiguraText("backend.upload_too_big"), FiguraToast.ToastType.ERROR);
                        break;
                        case 507:
                        FiguraToast.sendToast(new FiguraText("backend.upload_too_many"), FiguraToast.ToastType.ERROR);
                        break;
                        default:
                        FiguraToast.sendToast(new FiguraText("backend.upload_error"), FiguraToast.ToastType.ERROR);
                        break;
                    }
                });
                uploadRate.use();
            }
            baos.close();
        } catch (Exception e) {
            FiguraMod.LOGGER.error("", e);
        }
    }

    public static void uploadAvatar(Avatar avatar) {
        uploadAvatar(avatar, Destination.FSB_OR_BACKEND);
    }

    public static void fsbDeleteAvatarCompleted() {
        FiguraToast.sendToast(new FiguraText("backend.delete_success"));
    }

    public static void deleteAvatar(String avatar, Destination destination) {
        if (!fsb().connected() || !destination.allowFSB())
            return;

        String id = avatar == null || true ? "avatar" : avatar; //TODO - profile screen

        if (destination.allowFSB()) {
            fsb().deleteAvatar(id);
        }

        if (destination.allowBackend()) {
            queueString(Util.NIL_UUID, api -> api.deleteAvatar(id), (code, data) -> {
                responseDebug("deleteAvatar", code, data);

            switch (code) {
                case 200:
                    FiguraToast.sendToast(new FiguraText("backend.delete_success"));
                    break;
                case 404:
                    FiguraToast.sendToast(new FiguraText("backend.avatar_not_found"), FiguraToast.ToastType.ERROR);
                    break;
                default:
                    FiguraToast.sendToast(new FiguraText("backend.delete_error"), FiguraToast.ToastType.ERROR);
                    break;
                }
            });
        }
    }

    public static void deleteAvatar(String avatar) {
        deleteAvatar(avatar, Destination.FSB_OR_BACKEND);
    }

    public static void equipAvatar(List<Pair<UUID, String>> avatars) {
        // Account-wide cloud avatar selection is not used by Figura-Offline.
    }

    public static void getAvatar(UserData target, UUID owner, String id, String hash) {
        if (target.fromFSB() && fsb().connected()) {
            fsb().getAvatar(target, hash);
            return;
        }

        if (checkUUID(target.id)) {
            return;
        }

        queueStream(target.id, api -> api.getAvatar(owner, id), (code, stream) -> {
            String s;
            try {
                s = code == 200 ? "<avatar data>" : new String(IOUtils.toByteArray(stream));
            } catch (Exception e) {
                s = e.getMessage();
            }
            responseDebug("getAvatar", code, s);

            //on error
            if (code != 200)
                return;

            try {
                CompoundTag nbt = NbtIo.readCompressed(stream);
                CacheAvatarLoader.save(hash, nbt);
                target.loadAvatar(nbt);
            } catch (Exception e) {
                FiguraMod.LOGGER.error("Failed to load avatar for " + target.id, e);
            }
        });
        downloadRate.use();
    }

    public static void setBadge(int badgeId) {
        // Badges are part of the authenticated global cloud backend, not FSB.
    }

    public static void clearBadge() {
        // Badges are part of the authenticated global cloud backend, not FSB.
    }


    // -- ws stuff -- //


    private static void connectWS(String token) {
        if (ws != null) ws.disconnect();
        try {
            ws = KeyStoreHelper.websocketWithBackendCertificates(token);
            ws.connect();
        } catch (WebSocketException e) {
            FiguraMod.LOGGER.error(e.getMessage());
        }
    }

    private static void disconnectWS() {
        if (ws != null) ws.disconnect();
        ws = null;
    }

    private static boolean checkWS() {
        return ws != null && ws.isOpen() && backendStatus == 3;
    }

    public static void sendPing(int id, boolean sync, byte[] data) {
        if (!AvatarManager.localUploaded || !fsb().connected())
            return;

        try {
            fsb().sendPacket(new C2SPingPacket(id, sync, data));
            pingsSent++;
            if (lastPing == 0) lastPing = FiguraMod.ticks;
        } catch (Exception e) {
            FiguraMod.LOGGER.error("Failed to send ping", e);
        }
    }

    private static void subscribe(UUID id) {
        if (checkUUID(id) || !checkWS())
            return;

        WS_REQUESTS.add(new Request<>(Util.NIL_UUID, client -> {
            try {
                ByteBuffer buffer = C2SMessageHandler.sub(id);
                client.sendBinary(buffer.array());
                if (debug) FiguraMod.debug("Subbed to " + id);
            } catch (Exception e) {
                FiguraMod.LOGGER.error("Failed to subscribe to " + id, e);
            }
        }));
    }

    private static void unsubscribe(UUID id) {
        if (checkUUID(id) || !checkWS())
            return;

        WS_REQUESTS.add(new Request<>(Util.NIL_UUID, client -> {
            try {
                ByteBuffer buffer = C2SMessageHandler.unsub(id);
                client.sendBinary(buffer.array());
                if (debug) FiguraMod.debug("Unsubbed to " + id);
            } catch (Exception e) {
                FiguraMod.LOGGER.error("Failed to unsubscribe to " + id, e);
            }
        }));
    }

    public static void subscribeAll() {
        for (UUID uuid : SUBSCRIPTIONS)
            subscribe(uuid);
    }

    public static void unsubscribeAll() {
        for (UUID uuid : SUBSCRIPTIONS)
            unsubscribe(uuid);
        SUBSCRIPTIONS.clear();
    }

    private static FSB fsb() {
        return FSB.instance();
    }

    // -- resources stuff -- //


    private static InputStream request(HttpRequest request) throws Exception {
        HttpResponse response = NetworkStuff.client.execute((HttpUriRequest) request);
        return response.getEntity().getContent();
    }

    public static InputStream getResourcesHashes(String version) throws Exception {
        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectTimeout(15000)
                .setSocketTimeout(15000)
                .build();
        HttpGet httpGet = new HttpGet(HttpAPI.getUri("/assets/" + version));
        httpGet.setConfig(requestConfig);
        return request(httpGet);
    }

    public static InputStream getResource(String version, String resource) throws Exception {
        return request(new HttpGet(HttpAPI.getUri("/assets/" + version + "/" + resource)));
    }


    // -- global functions -- //


    public static boolean isConnected() {
        // when FSB is connected, it will handle all requests
        // so we don't need to check the connection to the backend
        // some code checks isConnected() to determine if it's ok to send packets
        if (fsb().connected()) {
            return true;
        }
        return api != null && checkWS();
    }

    public static boolean canUpload() {
        return fsb().connected() || isConnected() && uploadRate.check();
    }

    public static int getSizeLimit() {
        return fsb().connected() ? fsb().handshake().maxAvatarSize() : isConnected() ? maxAvatarSize : Integer.MAX_VALUE;
    }


    // -- request subclass -- //


    private static final class Request<T> {
        private final UUID owner;
        private final Consumer<T> consumer;

        private Request(UUID owner, Consumer<T> consumer) {
            this.owner = owner;
            this.consumer = consumer;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            return o instanceof Request && owner.equals(((Request) o).owner);
        }

        public UUID owner() {
            return owner;
        }

        public Consumer<T> consumer() {
            return consumer;
        }

        @Override
        public int hashCode() {
            return Objects.hash(owner, consumer);
        }

        @Override
        public String toString() {
            return "Request[" +
                   "owner=" + owner + ", " +
                   "consumer=" + consumer + ']';
        }

    }

    public enum Destination {
        BACKEND,
        FSB,
        BOTH,
        FSB_OR_BACKEND;

        public boolean allowBackend() {
            return false;
        }

        public boolean allowFSB() {
            switch (this) {
                case FSB:
                case BOTH:
                    return true;
                case BACKEND:
                    return false;
                case FSB_OR_BACKEND:
                    return org.figuramc.figura.backend2.FSB.instance().connected();
                default:
                    throw new IllegalArgumentException();
            }
        }
    }
}
