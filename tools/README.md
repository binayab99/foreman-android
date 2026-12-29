# Settings catalogue

`ext.py` reads the settings pages out of the Silo web source and writes `cat.json`; `gen.py` turns that into `app/src/main/assets/settings.json`.

Run both from this folder, with the Silo server source in `sw/` and its translations in `st/` (`st/catalog/en.arb`). `gen.py` also needs `keys_effective.txt`, the setting names your own server knows, one per line: the keys of the reply to `GET /api/v2/admin/settings/effective`. It is not kept in Git. Settings that have no page still show in the app under "All other settings".
