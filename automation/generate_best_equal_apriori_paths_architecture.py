#import codecs
import jinja2
import os
import numpy as np
import sys
import shutil
import math
import argparse
sys.path.append("../")

VIVADO_VERSION = 2021.2
# VIVADO_SETTINGS = "\"C:\\Xilinx\\Vivado\\2021.2\\settings64.bat\""

# Mirrors the logic in VerilogGenerator.scala
def gen_structure_list(n_paths, n_trees, max_depth, set_of_pes):
    structure_list = []
    if set_of_pes >= n_paths:
        n_loops = int(math.ceil(n_trees/(float(set_of_pes))))
        remaining_paths = n_paths
        while remaining_paths != 0:
            sets = int(math.ceil(set_of_pes/remaining_paths))
            structure_list = structure_list[:] + [[sets*max_depth, n_loops]]
            set_of_pes = set_of_pes - sets
            remaining_paths = remaining_paths - 1
    else:
        n_loops = int(math.ceil(n_trees/(float(n_paths))))
        for i in range(n_paths):
            structure_list = structure_list[:] + [[max_depth, n_loops]]

    return structure_list

#Number of paths decided apriori to try by hand different architecture configurations

def main():
    
    total, used, free = shutil.disk_usage("/")
    print("Total, used, free = ", total/10**9, used/10**9, free/10**9)
    if free // (2**30) < 4:
        print("NO SPACE")
        sys.exit(-10)

    #Random Forests parameters
    parser=argparse.ArgumentParser()

    parser.add_argument("--n-trees", help="Number of trees")
    parser.add_argument("--max-depth", help="Maximum depth of a tree")
    parser.add_argument("--min-depth", help="Minimum depth of a tree")
    parser.add_argument("--n-attr", help="Number of attributes of a sample")
    parser.add_argument("--n-classes", help="Number of classes for labeling")
    parser.add_argument("--n-paths", help="Number of parallel paths")
    parser.add_argument("--width", help="Bit width of a sample")
    parser.add_argument("--frq", help="Frequency of the circuit")
    parser.add_argument("--sets-of-pes", help="Sets of processing elements to split across the parallel paths")

    args=parser.parse_args()

    n_trees = int(args.n_trees)
    max_depth = int(args.max_depth)
    min_depth = int(args.min_depth)
    n_attr = int(args.n_attr)
    n_classes = int(args.n_classes)
    n_paths = int(args.n_paths)
    width = int(args.width)
    early_termination = 0
    n_depths = max_depth - min_depth + 1
    frq = int(args.frq)
    set_of_pes = int(args.sets_of_pes)

    # n_trees = int(sys.argv[1])
    # max_depth = int(sys.argv[2])
    # min_depth = int(sys.argv[3])
    # n_attr = int(sys.argv[4])
    # n_classes = int(sys.argv[5])
    # n_paths = int(sys.argv[6])
    # width = int(sys.argv[7])
    # early_termination = int(sys.argv[8])
    # n_depths = max_depth - min_depth + 1
    # frq = sys.argv[9]
    # set_of_pes = int(sys.argv[10])

    fsloader = jinja2.FileSystemLoader(r'./')
    env = jinja2.Environment(loader=fsloader)

    curdir = os.curdir

    # bram_size = 32*1024
    # instruction_per_bram = int(bram_size/64)
    # max_trees_per_set = int(n_depths*(instruction_per_bram/(2**(max_depth-1))))
    # necessary_set_of_pes = int(math.ceil(n_trees/max_trees_per_set))
     
    print("N paths", n_paths)
    print("Width", width)
    print("Sets of PEs", set_of_pes)
    
    os.chdir(f"{curdir}/../chisel_project")

    # set_of_pes = max(necessary_set_of_pes,n_paths)

    dma_bits = 2**int(np.log2(width))

    max_votation = n_trees #NON-WEIGHTED CASE, COMMENT THIS LINE AND UNCOMMENT MODEL TRAINING IF YOU WANT TO CONSIDER THE WEIGHTED CASE 

    #
    # Build chisel
    #

    print("Execution with depth, n_trees, freq, n_paths, n_attr equals to ",  max_depth, n_trees, frq, n_paths, n_attr)
    
    #sys.exit() #activate to debug the resource estimation models
    string = f"N paths: {n_paths}, Overall sets of PEs: {set_of_pes}, Width: {width}"

    cmd = f'sbt "runMain YoseUe_SATL.VerilogGenerator {n_trees} {max_depth} {min_depth} {n_attr} {n_classes} {n_paths} {width} {set_of_pes}"'
    success = os.system(cmd)

    if(success > 0):
        print("run failed")
        sys.exit(-10)

    os.chdir("../automation")

    stump_n_pes = int(set_of_pes) * int(math.ceil(float(max_depth) / 2.0))
    print("Total PEs ", stump_n_pes)

    #
    # Create block design 
    #

    cmd = 'yes "yes" | rm ./block_diagram/ -r'
    os.system(cmd)
    if(success > 0):
        print("Old block_diagram not deleted")

    if VIVADO_VERSION==2021.2:
        ps_version = 3
    else:
        ps_version = 5

    template = env.get_template('vivadoScript.tcl.jinja')
    width_bytes = int(width/8)
    dma_bytes = int(dma_bits/8)
    # In stump, the number of PEs (which is half of moyogi) is multiplied by 2 because it's used to hook the BRAMs
    template.stream(n_pes=stump_n_pes*2, dma_bits=dma_bits, trgt_freq=frq, width=width_bytes, dma_bytes=dma_bytes,ps_version=ps_version).dump('vivadoScript.tcl')

    # cmd = VIVADO_SETTINGS + f" & vivado -nojournal -nolog -mode batch -source vivadoScript.tcl"
    cmd = f"/bin/bash -c 'source /home/xilinx/Vivado/{VIVADO_VERSION}/settings64.sh && vivado -nojournal -nolog -mode batch -source vivadoScript.tcl'"
    success = os.system(cmd)

    if(success > 0):
        print("'project1' failed")
        sys.exit(-10)
    
    # 
    # Run sythesis, implementation and bitstream generation
    # 

    # Generate list of BRAMs to extract from the design
    structure_list = gen_structure_list(n_paths, n_trees, max_depth, set_of_pes)
    brams_to_extract = []
    for path in range(len(structure_list)):
        for pe in range(int(structure_list[path][0] / max_depth * math.ceil(max_depth / 2)) * 2):
            if path == 0:
                brams_to_extract.append(
                    "puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_" + str(pe) + "/bram_1/mem_reg_bram_0]]"
                )
            else:
                brams_to_extract.append(
                    "puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_" + str(pe) + "_" + str(path) + "/bram_1/mem_reg_bram_0]]"
                )
        brams_to_extract.append("\n")

    template = env.get_template('synth_and_impl.tcl.jinja')
    template.stream(extract_brams_command="\n".join(brams_to_extract), n_paths=n_paths).dump('synth_and_impl.tcl')
    print("\n".join(brams_to_extract))

    # cmd = VIVADO_SETTINGS + " & vivado -nojournal -nolog -mode batch -source synth_and_impl.tcl"
    cmd = f"/bin/bash -c 'source /home/xilinx/Vivado/{VIVADO_VERSION}/settings64.sh && vivado -nojournal -nolog -mode batch -source synth_and_impl.tcl'"
    success = os.system(cmd)

    if(success > 0):
        print("'project1' failed")

    cmd = 'mv ./block_diagram/block_diagram.gen/sources_1/bd/design_2/hw_handoff/design_2.hwh ./block_diagram/block_diagram.gen/sources_1/bd/design_2/hw_handoff/design_2_wrapper.hwh'
    success = os.system(cmd)
    if(success > 0):
        print("Rename of .hwh failed")

    deploydir = '../Deploys/DeployParametricDepth' + str(max_depth) + 'Trees' + str(n_trees) + 'Frq' + str(frq) + 'Paths' + str(n_paths) + 'Attr' + str(n_attr) + 'Sets' + str(set_of_pes) + '/'
    cmd = 'mkdir ..\\Deploys\\DeployParametricDepth' + str(max_depth) + 'Trees' + str(n_trees) + 'Frq' + str(frq) + 'Paths' + str(n_paths) + 'Attr' + str(n_attr) + 'Sets' + str(set_of_pes) + '\\'
    print(cmd)
    success = os.system(cmd)
    if(success > 0):
        print("Directory not created")
        
    cmd = 'cp ./block_diagram/block_diagram.gen/sources_1/bd/design_2/hw_handoff/design_2_wrapper.hwh ' + deploydir
    success = os.system(cmd)

    cmd = 'cp ./block_diagram/block_diagram.runs/impl_1/design_2_wrapper.bit ' + deploydir
    success = os.system(cmd)
    if(success > 0):
        print("'build' failed")
        # What is this for?
        cmd = '>> ../Deploys/DeployParametricDepth' + str(max_depth) + 'Trees' + str(n_trees) + 'Frq' + str(frq) + 'Paths' + str(n_paths) + 'Attr' + str(n_attr) + 'Attr' + str(n_attr) + '/FAIL.txt'
        os.system(cmd)

    cmd = 'cp ./block_diagram/block_diagram.gen/utilization_report.txt ' + deploydir
    os.system(cmd)
    if(success > 0):
        print("Utilization report not created")

    cmd = 'cp ./block_diagram/block_diagram.gen/timing_report.txt ' + deploydir
    os.system(cmd)
    if(success > 0):
        print("Timing report not created")
    
    # 
    # Generate MMI file
    # 

    brams = []
    with open("./bram_info.txt", "r") as file:
        for line in file:
            if line.strip() != "":
                brams.append(line.strip())

    mmi = """
    <?xml version="1.0" encoding="UTF-8"?>
    <MemInfo Version="1" Minor="0">
        <Processor Endianness="Little" InstPath="zynq_ultra_ps_e_0">
    """

    bram_size = 4096
    for i in range(len(brams)):
        placement = brams[i].split("_")[1]
        begin = i * bram_size
        end = begin + bram_size - 1
        mmi += f"""
        <AddressSpace Name="stump_bram_{i}" Begin="{begin}" End="{end}" CoreMemory_Width="32">
            <BusBlock>
                <BitLane MemType="RAMB32" Placement="{placement}">
                    <DataWidth MSB="31" LSB="0"/>
                    <AddressRange Begin="0" End="{bram_size - 1}"/>
                    <Parity ON="false" NumBits="0"/>
                </BitLane>
            </BusBlock>
        </AddressSpace>
        """

    mmi += """
        </Processor>
        <Config>
            <Option Name="Part" Val="xczu3eg-sbva484-1-i"/>
        </Config>
    </MemInfo>
    """

    with open(deploydir + "memory_map.mmi", "w") as file:
        file.write(mmi)

    print("Synthesis with " + str(max_depth) + " depth, " + str(n_trees) + " estimators in " + str(n_paths) + " paths with " + str(n_attr) + " attributes completed")

if __name__ == "__main__":
    main()