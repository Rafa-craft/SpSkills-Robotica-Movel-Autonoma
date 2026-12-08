/*----------------------------------------------------------------------------*/
/* Copyright (c) 2019 FIRST. All Rights Reserved.                             */
/* Open Source Software - may be modified and shared by FRC teams. The code   */
/* must be accompanied by the FIRST BSD license file in the root directory of */
/* the project.                                                               */
/*----------------------------------------------------------------------------*/

package frc.robot.commands.DriveCommands;

import edu.wpi.first.wpilibj.Timer;
import edu.wpi.first.wpilibj.smartdashboard.SmartDashboard;
import edu.wpi.first.wpilibj2.command.CommandBase;
import edu.wpi.first.wpilibj2.command.RunCommand;
import frc.robot.subsystems.ControlPanelSubsystem;
import frc.robot.subsystems.OmnidriveSubsystem;

public class BlinkLed extends CommandBase {

  private final OmnidriveSubsystem omnidriveSubsystem;
  private final Timer timer = new Timer();
  
  private boolean ledOn = false;
  private double toggle;
  /**
   * Creates a new BlinkLed.
   */
  
  
  // Called when the command is initially scheduled.
  public BlinkLed(OmnidriveSubsystem omnidriveSubsystem) {
    this.omnidriveSubsystem = omnidriveSubsystem;
    
    addRequirements(omnidriveSubsystem);

}

@Override
  public void initialize() {
    omnidriveSubsystem.setLedRunning(true);
    omnidriveSubsystem.setLedStopped(false);
    timer.reset();
    
    ledOn = false;
    toggle = 0;
    //controlPanelSubsystem.setLedReset(false);

  }

  // Called every time the scheduler runs while the command is scheduled.
  @Override
  public void execute() {
  
      //controlPanelSubsystem.setLedReset(ledOn);
    new RunCommand(()-> omnidriveSubsystem.stop(), omnidriveSubsystem ).withTimeout(10);
    
  }

  // Called once the command ends or is interrupted.
  @Override
  public void end(boolean interrupted) {
    //controlPanelSubsystem.setLedReset(false);
  }

  // Returns true when the command should end.
  @Override
  public boolean isFinished() {
    return false;
  }
}
