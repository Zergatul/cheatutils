/**
 * Fabric client game test API 6.x subset, backported onto the 4.3.5 API that ships with Fabric API for 1.21.11. On
 * 1.21.1, {@code fabric/src/gametestApi} provides API 4.3.5.
 * <p>
 * Each interface has the 6.x name and package layout, extends its 4.3.5 counterpart and adds what 6.x has. Tests port
 * from newer branches by replacing the {@code net.fabricmc.fabric.api.client.gametest.v1} import prefix with
 * {@code com.zergatul.cheatutils.gametest.api}. Screenshot options and dedicated servers use the Fabric types directly.
 */
package com.zergatul.cheatutils.gametest.api;
