package YoseUe_SATL

import chisel3._
import chisel3.util._
import chisel3.experimental._
import chisel3.stage.ChiselStage
import scala.math._
import spatial_templates.pe._
import spatial_templates.me._

class TreePEsWrapper(max_depth: Int, n_attr: Int, n_classes: Int, n_depths: Int, info_bit: Int, tree_bit: Int, attr_bit: Int, structure_list: List[List[Int]], best_width: Int, synthesis: Boolean = false) extends Module{
    // Check that the max and min depths are even
    // require(max_depth % 2 == 0)
    // require((max_depth - n_depths - 1) % 2 == 0)

    var total_trees = 0     // Total number of tress
    var n_pes = 0           // Total number of PEs to instantiate
    for(i <- 0 until structure_list.length){
        n_pes = n_pes + math.ceil(structure_list(i)(0).toFloat / 2).toInt            // One PE for each pair of depths
        total_trees = total_trees + structure_list(i)(1)
    }

    println("N_PES: %d".format(n_pes))
    
    var rounded_info_bit = 0    // info_bit rounded to the closest multiple of 8
    if (info_bit % 8 == 0) {
        rounded_info_bit = info_bit
    } else {
        rounded_info_bit = info_bit + 8 - info_bit%8
    }
    var rounded_tree_bit = 0    // info_bit rounded to the closest multiple of 8
    if (tree_bit % 8 == 0) {
        rounded_tree_bit = tree_bit
    } else {
        rounded_tree_bit = tree_bit + 8 - tree_bit%8
    }
    
    // IO of the whole design
    val wrapper_io = IO(new Bundle{
        val sample_in = new AxiSample(best_width)
        val sample_out = Flipped(new AxiSample(best_width))
    })

    // Instantiate 3 BRAM outward interfaces for each PE (the interface for Vivado to load the instructions)
    val width = if (synthesis) 32 else 64 
    val brams_io = Seq.fill(n_pes * 3)(IO(new BRAMLikeVivadoIO(width,13,synthesis)))

    // Create converterts
    val forward_converter = Module(new ForwardConverter(n_attr,n_classes,n_depths,info_bit,tree_bit,best_width))
    val backward_converter = Module(new BackwardConverter(n_attr,n_classes,n_depths,info_bit,tree_bit,rounded_info_bit,rounded_tree_bit,best_width))
    
    // Creare dispatcher and voter and connect them to converters
    val dispatcher = Module(new DispatcherPE(new ElemId(2,0,0,0), n_attr,n_classes,n_depths,info_bit,tree_bit,structure_list.length))
    val voter = Module(new VoterPE(new ElemId(2,0,structure_list.map(row=>row(0)).max + 4,0),n_attr,n_classes,n_depths,info_bit,tree_bit,structure_list.length))

    forward_converter.linkToDest(dispatcher)
    voter.linkToDest(backward_converter)

    // Cycle counting for performance mesurement
    val cycles_counter = RegInit(0.U.asTypeOf(UInt(32.W)))
    val counting = RegInit(false.B)
    val stop_count = RegInit(false.B)

    when(wrapper_io.sample_in.TVALID & !counting & !stop_count){
        counting := true.B
    }.elsewhen(voter.io.sample_out.valid & voter.io.sample_out.bits.last){
        counting := false.B
        stop_count := true.B
    }.otherwise{
        counting := counting
    }

    // Create paths
    if (synthesis) {
        var total_pes = 0
        for(i <- 0 until structure_list.length){
            val num_pes = math.ceil(structure_list(i)(0).toFloat / 2).toInt
            // Instantiate PEs of the path. If the j^th PE is multiple of max_depth, it is considered a root PE
            val pes = Seq.tabulate(num_pes)(j => Module(new TreePEwithBRAM(new ElemId(2, i, j, 0), n_attr, n_classes, n_depths, info_bit, tree_bit, attr_bit, j%max_depth == 0, structure_list(i)(1))))
            // Instantiate BRAM inward interfaces (viewed from the PE)
            val brams = Seq.tabulate(num_pes * 3)(j => Module(new BRAMBlackBoxAsymm(32, 64, 13))) 

            // Instantiate first and last interconnect and incrementer (the modules "around" the path)
            val first_interconnect = Module(new FirstInterconnectPE(new ElemId(2, i, 1, 0), n_attr, n_classes, n_depths, info_bit, tree_bit))
            val last_interconnect = Module(new LastInterconnectPE(new ElemId(2, i, num_pes + 2, 0), n_attr, n_classes, n_depths, info_bit, tree_bit))
            val increment = Module(new IncrementTreePE(new ElemId(2, i, num_pes + 3, 0), n_attr, n_classes, n_depths, info_bit, tree_bit))

            for (j <- 0 until num_pes) {
                // Link BRAMs to PEs
                brams(j * 3 + 0).io.b_en   := pes(j).pe_io.mem_root.enable_1
                brams(j * 3 + 0).io.b_wr   := pes(j).pe_io.mem_root.write_1
                brams(j * 3 + 0).io.b_addr := pes(j).pe_io.mem_root.addr_1
                brams(j * 3 + 0).io.b_din  := pes(j).pe_io.mem_root.dataIn_1
                pes(j).pe_io.mem_root.dataOut_1 := brams(j * 3 + 0).io.b_dout
                pes(j).pe_io.mem_root.dataOut_2 := DontCare                

                brams(j * 3 + 1).io.b_en   := pes(j).pe_io.mem_left.enable_1
                brams(j * 3 + 1).io.b_wr   := pes(j).pe_io.mem_left.write_1
                brams(j * 3 + 1).io.b_addr := pes(j).pe_io.mem_left.addr_1
                brams(j * 3 + 1).io.b_din  := pes(j).pe_io.mem_left.dataIn_1
                pes(j).pe_io.mem_left.dataOut_1 := brams(j * 3 + 1).io.b_dout
                pes(j).pe_io.mem_left.dataOut_2 := DontCare                

                brams(j * 3 + 2).io.b_en   := pes(j).pe_io.mem_right.enable_1
                brams(j * 3 + 2).io.b_wr   := pes(j).pe_io.mem_right.write_1
                brams(j * 3 + 2).io.b_addr := pes(j).pe_io.mem_right.addr_1
                brams(j * 3 + 2).io.b_din  := pes(j).pe_io.mem_right.dataIn_1
                pes(j).pe_io.mem_right.dataOut_1 := brams(j * 3 + 2).io.b_dout
                pes(j).pe_io.mem_right.dataOut_2 := DontCare                

                // Link BRAMs to BRAM IO
                for (k <- 0  until 3) {
                    brams(j * 3 + k).io.a_en := brams_io(total_pes * 3 + k).bram_en_a
                    brams(j * 3 + k).io.a_wr := brams_io(total_pes * 3 + k).bram_we_a(0)
                    brams(j * 3 + k).io.a_addr := brams_io(total_pes * 3 + k).bram_addr_a
                    brams(j * 3 + k).io.a_din := brams_io(total_pes * 3 + k).bram_wrdata_a
                    brams_io(total_pes * 3 + k).bram_rddata_a := brams(j * 3 + k).io.a_dout
                    brams(j * 3 + k).io.clk := brams_io(total_pes * 3 + k).bram_clk_a
                }

                total_pes += 1
            }

            // Link together PEs, interconnect, voter and dispatcher
            dispatcher.linkToDest(first_interconnect,first_interconnect.id.x)
            first_interconnect.linkToDest(pes(0))

            for(j <- 0 until num_pes){
                if(j == num_pes - 1){
                    pes(j).linkToDest(last_interconnect)
                }else{
                    pes(j).linkToDest(pes(j + 1))
                }
            }
            last_interconnect.linkToDest(increment)
            last_interconnect.linkToDest(voter, last_interconnect.id.x)
            increment.linkToDest(first_interconnect)
            backward_converter.addCyclesCounter(cycles_counter)
        }
        
        println("END SYNTHESIS PREPARATION")
    } else {
        // Analogous to the previous branch, except for the BRAM interface type, which is meant for simulation
        var total_pes = 0 
        for(i <- 0 until structure_list.length){
            val num_pes = math.ceil(structure_list(i)(0).toFloat / 2).toInt
            val pes = Seq.tabulate(num_pes)(j => Module(new TreePEwithBRAM(new ElemId(2, i, j, 0),  n_attr, n_classes, n_depths, info_bit, tree_bit, attr_bit, j%max_depth==0, structure_list(i)(1))))
            val brams = Seq.tabulate(num_pes * 3)(j => Module(new BRAMLikeMem1(new ElemId(2,i,j,0),64,13)))
            val first_interconnect = Module(new FirstInterconnectPE(new ElemId(2, i, 1, 0), n_attr, n_classes, n_depths, info_bit, tree_bit))
            val last_interconnect = Module(new LastInterconnectPE(new ElemId(2, i, num_pes + 2, 0), n_attr, n_classes, n_depths, info_bit, tree_bit))
            val increment = Module(new IncrementTreePE(new ElemId(2, i, num_pes + 3, 0), n_attr, n_classes, n_depths, info_bit, tree_bit))

            // Link BRAMs to PEs and BRAM IO
            Seq.tabulate(num_pes)( j => {
                brams(j * 3 + 0).connect(pes(j).pe_io.mem_root, 0, 0)
                brams(j * 3 + 1).connect(pes(j).pe_io.mem_left, 0, 0)
                brams(j * 3 + 2).connect(pes(j).pe_io.mem_right, 0, 0)
            })
            Seq.tabulate(num_pes)( j => {
                brams(j * 3 + 0).connect(brams_io(total_pes * 3 + j * 3 + 0), 1)
                brams(j * 3 + 1).connect(brams_io(total_pes * 3 + j * 3 + 1), 1)
                brams(j * 3 + 2).connect(brams_io(total_pes * 3 + j * 3 + 2), 1)
            })

            pes.map( _.pe_io.mem_root.dataOut_2 := DontCare )
            pes.map( _.pe_io.mem_left.dataOut_2 := DontCare )
            pes.map( _.pe_io.mem_right.dataOut_2 := DontCare )

            // Link together PEs, interconnect, voter and dispatcher
            dispatcher.linkToDest(first_interconnect,first_interconnect.id.x)
            first_interconnect.linkToDest(pes(0))

            total_pes += num_pes

            for(j <- 0 until num_pes){
                if(j == num_pes - 1){
                    pes(j).linkToDest(last_interconnect)
                }else{
                    pes(j).linkToDest(pes(j+1))
                }
            }
            
            last_interconnect.linkToDest(increment)
            last_interconnect.linkToDest(voter,last_interconnect.id.x)
            increment.linkToDest(first_interconnect)
            voter.linkToDest(backward_converter)
            backward_converter.addCyclesCounter(cycles_counter)
        }
        
        println("END SIMULATION PREPARATION")
    }

    
    // Connect input and output to converters
    wrapper_io.sample_in <> forward_converter.io.sample_in
    wrapper_io.sample_out <> backward_converter.io.sample_out

    // Increment cycle_counter
    cycles_counter := Mux(counting, cycles_counter + 1.U, cycles_counter)
}