package com.nuvio.app.features.plugins.runtime.js

/** Most characters the arguments of one host call may have together. The largest response `fetch` returns is 1 MB. */
internal const val MAX_PLUGIN_ARGUMENT_CHARS = 4 * 1024 * 1024

/** Most characters the arguments of all unfinished async host calls may have together: each keeps its own copy. */
private const val MAX_PLUGIN_PENDING_CHARS = 2 * MAX_PLUGIN_ARGUMENT_CHARS
private const val MAX_PLUGIN_ARGUMENTS = 16
private const val MAX_PLUGIN_LOG_CHARS = 10_000

/**
 * Wraps every host function so a call with too much text ends in a RangeError inside the plugin
 * (NUVIO-BUG-188). The limit has to be JavaScript: the bridge copies arguments onto the app's heap
 * before Kotlin sees them, and an array naming one string many times over grows with every copy.
 * So only text and plain values are passed on, never an object. `console` shortens instead of
 * failing: a log line must not end a plugin.
 *
 * Run it after the host functions are registered and before any other script. It keeps the
 * originals and the built-ins it needs to itself, so plugin code cannot reach or replace them.
 */
internal val hostCallGuardCode: String = """
    (function(root) {
        var apply = Reflect.apply, define = Object.defineProperty, toText = String, toJson = JSON.stringify;
        var RangeErrorType = RangeError, ErrorType = Error, PromiseType = Promise, then = Promise.prototype.then;
        var pendingChars = 0;
        function replace(owner, name, value) {
            define(owner, name, { configurable: true, writable: true, value: value });
        }
        function guard(name) {
            var original = root[name];
            replace(root, name, function() {
                if (arguments.length > $MAX_PLUGIN_ARGUMENTS) throw new RangeErrorType('Too many host call arguments');
                var chars = 0;
                for (var i = 0; i < arguments.length; i++) {
                    var value = arguments[i];
                    if (value !== null && (typeof value === 'object' || typeof value === 'function')) value = toText(value);
                    if (typeof value === 'string') chars += value.length;
                    if (chars > $MAX_PLUGIN_ARGUMENT_CHARS) {
                        throw new RangeErrorType('Host call arguments may have at most $MAX_PLUGIN_ARGUMENT_CHARS characters');
                    }
                    arguments[i] = value;
                }
                if (pendingChars + chars > $MAX_PLUGIN_PENDING_CHARS) {
                    throw new RangeErrorType('Too much text in unfinished host calls');
                }
                var result = apply(original, undefined, arguments);
                if (chars > 0 && result instanceof PromiseType) {
                    pendingChars += chars;
                    var done = function() { pendingChars -= chars; };
                    apply(then, result, [done, done]);
                }
                return result;
            });
        }
        function logText(value) {
            try {
                if (value !== null && typeof value === 'object' && !(value instanceof ErrorType)) value = toJson(value);
                value = toText(value);
                return value.length > $MAX_PLUGIN_LOG_CHARS ? value.slice(0, $MAX_PLUGIN_LOG_CHARS) + '...[truncated]' : value;
            } catch (e) {
                return '[unprintable]';
            }
        }
        function guardLog(name) {
            var original = console[name];
            replace(console, name, function() {
                var line = '';
                for (var i = 0; i < arguments.length && i < $MAX_PLUGIN_ARGUMENTS; i++) line += (i ? ' ' : '') + logText(arguments[i]);
                // Plugin code may have replaced slice.
                if (line.length <= $MAX_PLUGIN_ARGUMENT_CHARS) apply(original, console, [line]);
            });
        }
        Object.getOwnPropertyNames(root).forEach(function(name) {
            if (name.indexOf('__') === 0 && typeof root[name] === 'function') guard(name);
        });
        ['log', 'error', 'warn', 'info', 'debug'].forEach(guardLog);
    })(globalThis);
""".trimIndent()
