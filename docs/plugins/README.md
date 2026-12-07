# moeGramX Plugin Engine

The plugin engine lets JS scripts modify any part of the app. A plugin runs inside
a [QuickJS-NG](https://quickjs-ng.github.io/quickjs/) JavaScript interpreter (one runtime per plugin,
each on its own thread) and can hook any Java method in the running process by its source name,
inspect and rewrite arguments and results, read and write fields, call methods, and build UI.
The hooking itself is done by [LSPlant](https://github.com/LSPosed/LSPlant) (ART method hooking) with
[shadowhook](https://github.com/bytedance/android-inline-hook) as the inline-hook backend. See
[ARCHITECTURE.md](ARCHITECTURE.md) for more about the engine internals.

Only `arm64-v8a` and `armeabi-v7a` are supported (shadowhook ships arm-only libraries). The engine is
built only for ART flavours (minSdk 21+), the Dalvik legacy flavour has no plugin engine.

## Building from source

LSPlant is built from git master rather than taken from Maven Central, because older releases don't
know about Android 15-17 symbol changes. Run once before building the app:

```bash
scripts/build-lsplant.sh
```

which initializes the LSPlant submodules and publishes `org.lsposed.lsplant:lsplant:6.4` to Maven
Local (JDK 21 is needed — Java 25 breaks LSPlant's Kotlin build). Then build the app as usual.

## Managing plugins

Plugins are managed in **Settings** → **moeGramX options** → **Plugins**: install a `.js` from the file
picker, toggle with a tap, swipe left to uninstall, and a red "Show error" button appears whenever a
plugin has failed.

## The JS API

Classes come from the app's classloader, resolved by fully-qualified name:

```js
var View = Java.use('android.view.View');
var ListItem = Java.use('org.thunderdog.challegram.ui.ListItem');
var JMath = Java.use('java.lang.Math');
```

A class handle gives you statics and constructors. Method overloads are matched automatically against
the arguments you pass - the lookup walks superclasses, and numeric/string arguments are coerced to
the declared parameter types. When two overloads accept the same argument kinds, pass an optional
hints array of simple or fully-qualified type names:

```js
View.$static('generateViewId');                      // View.generateViewId();
Screen.$static('dp', ['float'], 4);                  // Screen.dp(4);
Integer.$static('parseInt', '123');                  // Integer.parseInt("123");
JMath.$sget('PI');                                   // Math.PI;
```

Instance handles are created by constructors (`$new`) or received as return values and hook
payload members. On an instance you can call methods (inherited ones resolve too), and read and
write fields:

```js
var item = ListItem.$new(['int', 'int', 'int',       // new ListItem(0, 0, 0, "text");
'CharSequence'], 0, 0, 0, 'text');
item.call('getId');                                  // item.getId();
```

Methods and fields are resolved with `setAccessible(true)`, so private members are accessible too by
default.

You can free a handle you no longer need with `Java.release(handle)`, but handles are also freed
automatically when the plugin's runtime is destroyed.

Hooks are the heart of the API. Hook any declared method of a class by name:

```js
var hookId = SomeClass.hook('methodName', {
  params: ['Context', 'CustomRecyclerView'],         // optional overload hints
  priority: 100,                                     // higher runs first
  receiver: 'org.thunderdog.challegram.ui.SettingsController',
                                                     // optional: only wake JS when the
                                                     // receiver is exactly this class
  before: function (p) {
    // p = { phase, isStatic, this, args, result };  p.this / p.args[] / p.result are live handles
    // return {action:'replace', v: x}               skip the original, return x
    // return {action:'modify', args:[...]}          rewrite the arguments
    // returning nothing or {action:'proceed'} lets the original call through
  },
  after: function (p) {
    // return {action:'replace', v: x}               // override the result
  }
});
Java.unhook(hookId);                                 // remove a hook
```

Hook callbacks run on the thread that called the hooked method. However, if the plugin's own JS thread
calls a hooked method (through `.call()` from a timer, for example), the callback does not recurse
into itself - the engine detects the nested dispatch and skips the callback, letting the original
method run.

View mutations must happen on the Android main thread, and hook callbacks often run on it already, but
when they run on the JS thread (timers, `__start`, etc), use `Java.runOnUiThread`. It runs the whole
batch on the main thread in order, skipping null entries, and discards results:

```js
Java.runOnUiThread([
  header.uiSet('visibility', 0),
  adapter.uiCall('notifyDataSetChanged'),
  UI.uiStatic('showToast', ['CharSequence', 'int'], 'done', 0)
]);
```

Posted operations run later on the main thread, so do not `Java.release` handles passed to
`Java.runOnUiThread` before the batch has actually run. Note that dropping the JS reference (setting
the variable to null) is not a release and is always safe, because the posted operation captured the
handle id string already.

Handles you want to keep using after the callback that produced them must be transferred with
`Java.keep(handle)`. Payload handles are freed when the dispatch ends, and `Java.keep` marks them to
survive that cleanup. Kept handles persist until you release them or the runtime is destroyed. Handles
your plugin creates through its own bridge calls (`.call`, `$new`, ...) are not payload handles and
already persist, so they don't need keeping.

Every plugin has a persistent key-value store, synchronous from JS. Values must be JSON-serializable
(strings, numbers, booleans, null, arrays, plain objects), and `storage.get` returns null for a missing
key:

```js
storage.set('state', 'on');
var v = storage.get('state');
```

Timers are cooperative and run on the plugin's own thread, so heavy work belongs in a `setTimeout`
callback rather than at the top level:

```js
setTimeout(function () { /* runs later, on the JS thread */ }, 100);
```

The plugin's log channel lands in logcat under `mgx-plugin[<id>]` (the bootstrap's `__reportError`
routes uncaught errors there too):

```js
log('something happened: ' + detail);
```

## Lifecycle

When a plugin is enabled, the engine evaluates the script and then calls `__start()` if the plugin
defines it, which runs during app boot for enabled plugins or immediately when toggled on mid-session.
Top-level code and `__start()` both run at boot, and since plugins start before the first activity,
anything from `Application.onCreate` onward can be hooked from there. The one thing a plugin cannot
reach is code that ran before the engine itself initialized (the `Application` constructor and
`attachBaseContext`).

When a plugin is disabled, uninstalled, or suspended, the engine calls `__stop()` (if defined) before
tearing down hooks and the runtime - this is the plugin's chance to undo its own side effects, such as
removing buttons it added or restoring view parents. The engine guarantees hooks are installed and
removed with plugin state, anything else a plugin does to live UI is its own responsibility.

A plugin that throws a error inside a hook callback, hangs past the hook timeout, returns garbage, or
whose runtime dies is suspended automatically. The app keeps running because every dispatch falls
through to the backup on failure. The plugin's switch stays on, and tapping it restarts the plugin
fresh. The red "Show error" button below the switch shows the complete error.

## Safe mode

The engine has a safe mode, so a crashing plugin never locks you out of the app. Long-press the app icon
in the launcher and tap the **Safe mode** shortcut - the app restarts without starting any plugin. In
safe mode the Plugins menu is still accessible, letting you disable or uninstall the bad plugin.
Installing a plugin in safe mode only saves the file, and toggling only changes the saved state —
nothing executes until you tap the recovery row at the top of the Plugins menu, which leaves safe mode
and starts the enabled plugins.

## Troubleshooting

Logcat is the primary tool for troubleshooting. The tags are: `PluginManager` (lifecycle, safe mode),
`PluginRuntime` (dispatch failures), `JavaHooker` (hook install/uninstall, re-entrant skips),
`JavaBridge` (per-op failures with full stack), `MgxNative` (LSPlant init), `mgx-native`
(symbol resolution), `qjsplugin` (eval and JS errors), and `mgx-plugin[<id>]` (plugin-reported
messages).
