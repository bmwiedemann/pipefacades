# Pipe Facades

Thin cover plates for the pipes, tubes and cables of other mods (Forge 1.20.1).
A facade looks like any plain full block, so a pipe can disappear into a wall, floor or ceiling.

## In the game

- **Craft**: one plain block + one iron nugget, anywhere in the grid, gives 6 facades of that block.
  "Plain" means a full cube with an ordinary model and no block entity (stone, planks, glass, logs, ...).
- **Attach**: right-click a side of a pipe with the facade. Each of the six sides takes its own facade.
  Logs and other turnable blocks take the direction they would get if placed that way.
- **Remove**: hit the facade (left-click). It drops; the pipe stays. Breaking the pipe drops its facades too.
- Facades are part of the outline and of the collision of the pipe: you can walk on them.
- **Through a wall**: put the facade on the end of a pipe and carry on with the next pipe on the other side of it.
  The plate then gets an opening the size of the pipe, so the pipe (and what travels in a glass tube) passes through.
  A pipe end with nothing behind it keeps a closed plate.

Not done: facades do not block light, and mobs do not take them into account when finding a path.

## Which pipes take facades

Everything in the block tag `pipefacades:facadable`. Shipped entries (all optional, so missing mods do no harm):

- Simple Copper Pipes: pipes, fittings and filters (through its own tags)
- Aperture Tubes: tube, junction, extractor, storage, requester, puller
- Pipez, Mekanism and Mekanism Extras transmitters, Thermal Dynamics ducts, Pretty Pipes (+ fluids), Powah cables,
  CC: Tweaked cable, Embers pipes, Energized Power, Tubes Reloaded, Classic Pipes, Fast Pipes, Refined Pipes,
  Unflavoured Pipes, Better Fluid Pipes, Quark pipe, Industrial Foregoing Souls, Ad Astra cables and pipes,
  Create and Create: TFMG fluid pipes

Only Simple Copper Pipes and Aperture Tubes have been tried in the game. For the others the block ids were read
out of the mods' jars, nothing more.

Mods that bring their own facades or covers are left out on purpose (AE2, Refined Storage, Integrated Dynamics,
XNet, Ender IO, GregTech, PneumaticCraft, Cyclic, Tom's Storage, ElementalCraft, Immersive Engineering, ...).

### Adding another pipe mod

Usually a data pack is enough. `data/pipefacades/tags/blocks/facadable.json`:

```json
{
  "replace": false,
  "values": [
    { "id": "somemod:some_pipe", "required": false }
  ]
}
```

The tag `pipefacades:not_a_facade` lists blocks that no facade may look like.

For what a tag cannot express there is a small API, `com.pipefacades.api.PipeFacadesApi`:

- `registerFacadable(Predicate<BlockState>)` for blocks that cannot be listed (ids made at runtime, as GregTech does)
- `registerCompat(Block, FacadeCompat)` to decide per side whether a facade may go on, whether the pipe is still
  drawn when it is boxed in on all sides, and where a facade is open for the pipe to pass through
  (by default worked out from the shapes of the pipe and its neighbour)
- `getFacade` / `setFacade` to read and change facades from code

## How it works

- Facades are kept per level (`data/pipefacades.dat` of each dimension), not in the pipe: the pipe block is never touched.
- Three mixins: block states get the plates added to their shapes, a level drops the facades of a block that goes away,
  and the client wraps the models of facadable blocks so that the plates are drawn with the block
  (this goes through the normal model path, so no special renderer is needed).

## Building and testing

```
JAVA_HOME=/usr/lib64/jvm/java-17-openjdk-17 ./gradlew build              # build/libs/pipefacades-1.0.1.jar
JAVA_HOME=... ./gradlew runGameTestServer                                # game tests against Aperture Tubes (libs/)
JAVA_HOME=... ./gradlew -Pconnector runGameTestServer                    # the same plus Simple Copper Pipes
JAVA_HOME=... ./gradlew -Pconnector -Pshowcase runClient                 # builds a demo scene, writes run/screenshots, quits
```

`-Pconnector` adds Sinytra Connector and Forgified Fabric API to the run, so that the Fabric jar of Simple Copper Pipes
in `run/mods` is loaded (use its `-forge-connector` jar: the one with FrozenLib inside does not start on Forge).
Jars in `libs/` named `<name>-<version>.jar` are loaded into every development run.
