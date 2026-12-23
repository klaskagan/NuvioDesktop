package com.nuvio.app.features.plugins.runtime.js

/** Most characters one argument of a host call may have. The largest response `fetch` returns is 1 MB. */
internal const val MAX_PLUGIN_ARGUMENT_CHARS = 8 * 1024 * 1024

private const val MAX_PLUGIN_ARGUMENTS = 16
private const val MAX_PLUGIN_LOG_CHARS = 10_000

/**
 * Wraps every host function so a call with too much text ends in a RangeError inside the plugin
 * (NUVIO-BUG-188). The limit has to be JavaScript: the bridge copies arguments onto the app's heap
 * before Kotlin sees them, and an array naming one string many times over grows with every copy.
 * So only text and plain values are passed on, never an object.
 *
 * Run it after the host functions are registered and before any other script. It keeps the
 * originals and the built-ins it needs to itself, so plugin code cannot reach or replace them.
 */
internal val hostCallGuardCode: String = """
    (function(root) {
        var apply = Reflect.apply, define = Object.defineProperty, toText = String, toJson = JSON.stringify;
        var RangeErrorType = RangeError, ErrorType = Error;
        function check(value) {
            if (value !== null && (typeof value === 'object' || typeof value === 'function')) value = toText(value);
            if (typeof value === 'string' && value.length > $MAX_PLUGIN_ARGUMENT_CHARS) {
                throw new RangeErrorType('A host call argument may have at most $MAX_PLUGIN_ARGUMENT_CHARS characters');
            }
            return value;
        }
        function guard(owner, name, prepare) {
            var original = owner[name];
            define(owner, name, {
                configurable: true,
                writable: true,
                value: function() {
                    if (arguments.length > $MAX_PLUGIN_ARGUMENTS) throw new RangeErrorType('Too many host call arguments');
                    for (var i = 0; i < arguments.length; i++) arguments[i] = check(prepare ? prepare(arguments[i]) : arguments[i]);
                    return apply(original, undefined, arguments);
                }
            });
        }
        function logText(value) {
            if (value !== null && typeof value === 'object' && !(value instanceof ErrorType)) {
                try { value = toJson(value); } catch (e) { value = '[object]'; }
            }
            value = toText(value);
            return value.length > $MAX_PLUGIN_LOG_CHARS ? value.slice(0, $MAX_PLUGIN_LOG_CHARS) + '...[truncated]' : value;
        }
        Object.getOwnPropertyNames(root).forEach(function(name) {
            if (name.indexOf('__') === 0 && typeof root[name] === 'function') guard(root, name);
        });
        ['log', 'error', 'warn', 'info', 'debug'].forEach(function(name) { guard(console, name, logText); });
    })(globalThis);
""".trimIndent()
