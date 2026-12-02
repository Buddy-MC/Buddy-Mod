package com.buddymc.buddy.api.maps;

import com.buddymc.buddy.api.BuddyPlugins;
import com.buddymc.buddy.api.script.BuiltinModules;

/**
 * 把可选的 maps-api 观察入口接到 Buddy 的脚本 API。
 *
 * <p>只有 maps-api 模组存在时才会加载本类；没有它时 Buddy 完全不注册
 * {@code maps} 组，也不会因为缺类而启动失败。
 */
public final class MapsConsumer {

    private MapsConsumer() {}

    public static void install() {
        BuddyPlugins.registerHost(buddy -> buddy.api("maps",
                "Read-only MAPS Part II observations and script-scoped event waits. "
                        + "Call buddy.maps.observe(...) to read, buddy.maps.await(...) to wait for one event, "
                        + "buddy.maps.actions(...) to discover actions, buddy.maps.open(...) then buddy.maps.act(...) to configure an open machine, buddy.maps.open_item(...) for a worn backpack, then buddy.maps.backpack_act(...); "
                        + "available only when the maps-api mod is installed.",
                MapsTools.class));
        BuiltinModules.register("buddy.event", """
                ---Script-scoped MAPS event callbacks.
                ---Register handlers, then call buddy.event.wait(...) to wait for one event and dispatch it.
                local M = {}
                local handlers = {}

                ---@param event_type string|nil nil or "" means every event
                ---@param subject table|nil reserved for future subject filters
                ---@param fn function receives the event; return true when handled
                function M.on(event_type, subject, fn)
                  handlers[#handlers + 1] = { type = event_type, subject = subject, fn = fn }
                  return #handlers
                end

                local function wait_opts(opts)
                  return {
                    event_type = opts.event_type,
                    dimension = opts.dimension,
                    x = opts.x,
                    y = opts.y,
                    z = opts.z,
                    seconds = opts.seconds
                  }
                end

                ---Wait for one MAPS event and call the matching handlers.
                ---@param opts table passed to buddy.maps.await
                function M.wait(opts)
                  local ev = buddy.maps.await(wait_opts(opts))
                  if not ev.ok then
                    return ev
                  end
                  ev.handled = false
                  for _, h in ipairs(handlers) do
                    if h.type == nil or h.type == "" or h.type == ev.type then
                      local handled = h.fn(ev)
                      if handled then
                        ev.handled = true
                      end
                    end
                  end
                  return ev
                end

                ---Keep waiting, dispatching each event until a wait fails or max_events is reached.
                ---@param opts table passed to buddy.maps.await, plus max_events (default 100)
                function M.loop(opts)
                  local max_events = opts.max_events or 100
                  for _ = 1, max_events do
                    local ev = M.wait(opts)
                    if not ev.ok then
                      return ev
                    end
                  end
                  return {
                    ok = false,
                    failure_code = "loop_limit",
                    message = "event loop reached max_events=" .. max_events
                  }
                end

                return M
                """);
    }
}
