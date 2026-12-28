# SMSMCraft forums and store

The whole site: forums, player accounts, staff tools and a store that takes payment through Tebex.

## Run it

You need [Node.js](https://nodejs.org) 22.13 or newer. Nothing else to install.

    node server.js

Open http://localhost:3000 and **register straight away: the first account becomes the owner.**

## Put it online

It needs a host that keeps a Node program running and keeps its files, such as a small VPS.
Static hosts (GitHub Pages, Netlify) can't run it.

1. Copy this folder to the server, and copy `.env.example` to `.env`.
2. Set `SITE_URL` to your real address, starting with `https://`.
3. Put it behind Caddy or nginx for https, and set `TRUST_PROXY=1`. With Caddy that is:

       www.smsmcraft.com {
           reverse_proxy localhost:3000
       }

4. Keep it running with systemd or pm2, and block port 3000 from outside.

If SMSMCraft.com already points at the Minecraft server, use `www.` or a machine that can serve both:
the game uses port 25565 and the site uses 80 and 443, so they don't clash.

## Take payments

Until this is done, checkout saves test orders and charges nothing.

1. Create a store at [tebex.io](https://www.tebex.io), install its plugin on your server, and make a package for each product.
2. Put the public token and private key from Tebex in `.env`, then restart.
3. On the site, open Manage, Products, Edit, and fill in each Tebex package ID. Prices then come from Tebex.
4. Buy something cheap yourself before you announce it.

## Change things

Manage, Settings: name, server IP, tagline, Discord link, vote links, About us text, currency. Manage, Products: everything in the store.
News on the home page is whatever staff post in Announcements. For a live countdown, put this on its own line in
the post (the time is UTC): `[countdown 2027-01-31 18:00]`

Boards are in the `boards` table of the database; the starting list is `BOARDS` in `public/core.js`.

## Good to know

- Registering doesn't prove someone owns that Minecraft username. Check in game before giving anyone a staff role.
- Everything is stored in `data/`. Back that folder up. Stop the site first, or copy all the files in it together.
- There is no email, so an admin resets forgotten passwords from Manage, Players.
- Ban appeals can be read only by their author and staff.
- Mojang doesn't allow selling gameplay advantages or capes. The sample products are cosmetic or shared with everyone. Read the [Minecraft usage guidelines](https://www.minecraft.net/en-us/usage-guidelines) before adding more.
- `node --test` runs the tests.
