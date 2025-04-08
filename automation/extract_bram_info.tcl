open_project ./block_diagram/block_diagram.xpr
open_run impl_1

# Call UpdateMEM
updatemem -force -meminfo ../../Deploys/DeployParametricDepth5Trees10Frq166Paths4Attr5/memory_map.mmi -data ../sample.mem -bit ../../Deploys/DeployParametricDepth5Trees10Frq166Paths4Attr5/design_2_wrapper.bit -proc zynq_ultra_ps_e_0 -out design_2_wrapper_updated.bit

exit