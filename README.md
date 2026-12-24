# metro-dynmap

Draws [Metro](https://github.com/craftgame-net/metro) lines on the dynmap web map. The map follows every edit, rebuild
and reload of the metro.

## What it draws

- One line between the two directions of a metro line, with its real bends. Platforms and turning loops are left out.
- A line that ends at the track of another line is drawn up to it. Other tracks between lines are left out.
- Lines that run on the same track are drawn next to each other.
- A line may close to a ring over the track of another line. Mark a station as a terminal in Metro to end the line there.
- Stations are not drawn. You can mark them with dynmap's own markers.

Set the color of a line with `/metro line color <line> <#RRGGBB>`. A line without a color is white. The layer name, line
width, opacity, height, the gap between lines on one track and how far sharp corners are cut are in `config.yml`.

## Installation

Put the jar in `plugins/` next to dynmap and a version of Metro that has the API.

## Building

Needs JDK 25 and a checkout of Metro in `../metro`.

```shell
./gradlew build
```

The jar is written to `build/libs/Metro-Dynmap.jar`.
