# Plugin Engine Architecture

## How the engine works

`MgxNative` initializes LSPlant with the shadowhook inline hooker and the symbol resolver described
below. `JavaHooker` registers one hook entry per hooked Java method, carrying a
priority-ordered list of subscribers, so several plugins can hook the same method without stacking
a second ART hook. `MgxHooker` is the LSPlant hooker. `JavaBridge` is the JS-to-Java reflection bridge
and owns the object handles. `PluginRuntime` owns one QuickJS context per plugin and dispatches hook
callbacks synchronously to the plugin's thread with a hard timeout. `PluginManager` handles install,
enable/disable, uninstall, persisted metadata (including the last error), and per-plugin KV storage.
`PluginBridge` routes the single `__bridge(kind, payload)` call from native into Java. The bootstrap
script (`app/src/main/assets/mgx/bootstrap.js`) turns all of this into the JS API documented in
[README.md](README.md).

The engine ships a small custom ART symbol resolver (`app/jni/plugins/art_symbol_resolver.cpp`) that
reads the real symbol tables of the device's `libart.so` at runtime - both `.dynsym` and the
xz-compressed `.gnu_debugdata` mini-ELF that carries the hidden symtab.

The release build must keep R8 obfuscation off - plugins reflect and hook app members by their
original source names, so renaming breaks them. `app/proguard-rules.pro` therefore has
`-dontobfuscate`, keeps for the engine's JNI classes (`QuickJS`, `MgxNative`, `MgxHooker`), keeps
for `R$*` classes (R8 inlines resource IDs and strips the classes), and whole-tree keeps for the
client's own code (`org.thunderdog.challegram.**`, `moe.kirao.mgx.**`, `org.drinkless.**`,
`vkryl.**`), because shrinking strips reflection-only members that plugins reach by name.

## The protocol

All JS-to-Java communication goes through one native function, `__bridge(kind, payload)`, exposed to
every plugin's global scope. The JS side stringifies a plain object with `JSON.stringify`, the native
layer upcalls into Java, and Java answers with a JSON string that the native layer parses back into a
JS object before returning it. The `kind` is a short string: `java` (a reflection operation),
`storage.get`/`storage.set` (the plugin's persisted KV store), `time.now`/`time.schedule` (clock and
timer scheduling), and `plugin.error` (the plugin's log channel — logged to logcat under the tag
`mgx-plugin[<plugin id>]`).

Inside a `java` request, the `op` field selects the operation: `find` (load a class by name), `new`
(constructor), `static` (static method call), `call` (instance method), `get`/`set` (fields, with
`cls` for statics or `h` for an instance handle), `release` (drop a handle), `hook`/`unhook`, and
`post` (run a batch of operations on the Android main thread). Arguments, results, and hook payloads
all travel as JSON. Live Java objects cannot travel as JSON, so they are represented as handle strings
like `"@h17"`. Hook callbacks dispatch the other way: the host builds a JSON payload (`phase`,
`isStatic`, `this`, `args`, `result`, plus the callback key), sends it synchronously to the plugin's
thread, and expects either a JSON decision object (`{action:'proceed'}`, `{action:'replace', v:...}`,
`{action:'modify', args:[...]}`) or a string beginning with an internal `\u0001ERR\u0001` marker,
which means the callback threw — the message and JS stack then become the plugin's recorded error and
the plugin is suspended.

If a bridge operation fails on the Java side (missing class, no matching overload,
IllegalAccessException, stale handle, etc), the response carries an `err` field instead of a result,
and the bootstrap throws it as a JS `Error` — so plugin code sees ordinary exceptions. Exceptions
thrown inside a hook callback propagate the same way and suspend the plugin, they are never swallowed.
