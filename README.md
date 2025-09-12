# Kengai: a domain-specific architecture for random forest inference
Kengai is an architectural improvement of [Moyogi](https://ieeexplore.ieee.org/document/11008957), a domain-specific architecture for random forest inference. By fusing together consecutive pairs of PEs, we manage to achieve double the speed of Moyogi and enable the execution of twice as many trees. For more information about the architectural differences with Moyogi, you can read the technical paper.

# Examples
Inside the `software_host/Deploys` folder you will find a series of different example configurations that have already been synthesized and loaded with valid random forests. To run them, you simply need to upload them to your Ultra92 v2 board along with the `software_host/execution_on_board.ipynb` notebook. Once you have done this, you must configure in the last cell of the notebook the path to the `Deploys` folder on your board by changin the variable `root_folder`, then you can run all cells of the notebook in order to execute the bitstreams. Once all cells have been executed, you should see as the output of the last cell a series of succesful messages along with the latency and throughput of each configuration.

# Documentation
## Requirements
Here is the list of the required software to build a working bitstream:
- Any Python environment, along with something to run notebooks (such as Jupyter)
- OpenJDK 17.0.13
- Scala 3.6.3
- SBT 1.10.10
- Vivado 2021.2 (Although newer versions can be used by editing the appropriate variables at the top of the `automation/generate_best_equal_apriori_paths_architecture.py` file)
- The Avnet Ultra96 v2 board

## Usage
After installing the required software, you must configure the path of Vivado at the top of the `automation/generate_best_equal_apriori_paths_architecture.py` script. Note that the script is written to be executed on Windows, but it can be easily adapted to run on any Unix system by editing how Vivado is called with the `system` function. One last path to configure is found at the top of the `automation/vivadoScript.tcl.jinja` file: you must insert the path to the folder where Vivado has saved the Ultra96 v2 board.

Once everything is configured, you can open the `automation/stump_even_synthesis_automation.py` file and change the variables at the top of the file to chose which configuration should be synthesized by the script. The key things you might want to change are:
- `n_paths`: number of parallel paths
- `max_depths`: the maximum depth a tree can reach
- `n_trees`: the number of trees to be executed
- `set_of_pes`: the number of sets of PEs (reference the paper for clarification)
You may notice that the last trhee fields are arrays, this is to ease the systhesis of multiple configurations at a time without manual intervention.

At this point you can sythesize your desired configuration by simply running inside the `automation` directory:

    python3 stump_even_synthesis_automation.py

If the synthesis is successful, you will see a `Deploys` folder appear at the root of the project, with another folder inside containing the results of the synthesis, mainly the bitstream and a memory map.

Now that we have a bitstream for our design, we must initialize its BRAMs with the values of a random forest. To do so, we must copy the `Deploys/DeployParametricDepth...` folder to the `software_host/Deploys` folder, then we can execute the `software_host/compilation_and_execution.ipynb` notebook, running all cells starting from the first to the last. Note that the last cell is the entry point of the notebook and its what will call all the other functions. This notebook trains a random forest of the appropriate size and then serializes the information about each node in each tree to be inserted as initial values of the BRAMs with the [UpdateMEM flow](https://docs.amd.com/r/en-US/ug1580-updatemem).

Once all of this is done, the directory we moved in `software_host/Deploys` will contain the updated bitstream and is ready to be loaded on the board and executed. To run it, you simply need to upload the `software_host/Deploys/DeployParametricDepth...` folder to your Ultra92 v2 board along with the `software_host/execution_on_board.ipynb` notebook. Once you have done this, you must configure in the last cell of the notebook the path to the `Deploys` folder on your board by changing the variable `root_folder`, then you can run all cells of the notebook in order to execute the bitstream. Once all cells have been executed, you should see as the output of the last cell a series of succesful messages along with the latency and throughput of each configuration.

## Project structure
The construction of a final working bitstream is divided into three distinct phases: verilog generation, synthesis and BRAM initialization. The project's root directory is divided to reflect this, so here are the folders where the codebase lives:
-  `chisel_project`: this directory contains the [Chisel](https://www.chisel-lang.org/) code that generates our architecture. Chisel is an hardware construction language for designing parametric circuits. The source code of the circuit can be found under `chisel_project/src/main/scala`.
-  `automation`: this directory is where you can find the automations that generate specific configurations of our circuit and synthesize them. The automations also extract some information from the sythesized circuit such as BRAM names to be used in the later step. The two main files that are relevant to Kengai are `automation/stump_even_synthesis_automation.py` and `automation/generate_best_equal_apriori_paths_architecture.py`, which is called by the first file.
-  `software_host`: in this directory you will find the code to train a random forest and load it's data through the UpdateMEM flow as the initial value of the BRAMs in the bitstream generated earlier. The logic for doing these things is held inside the `compilation_and_execution.ipynb` notebook.

## Build directories
All the resulting files from the synthesis of a configurations are saved in a `Deploys` folder at the root of the projects. To update the initial values of the BRAMs of a configuration, the corresponding foldere under `Deploys` must be moved to the `software_host/Deploys` folder, so it can be detected by the `compilation_and_execution.ipynb` notebook.
